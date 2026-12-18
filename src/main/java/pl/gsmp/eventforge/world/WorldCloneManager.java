package pl.gsmp.eventforge.world;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.core.Tasks;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Tryb WORLD_CLONE: tworzy kopię świata eventu i ją usuwa po evencie.
 * <ul>
 *   <li>Kopiowanie plików odbywa się na wątku async – nie blokuje regionów.</li>
 *   <li>Załadowanie / wyładowanie świata jest operacją globalną – wykonywane w GlobalRegionScheduler.</li>
 * </ul>
 * Uwaga: na Folia dynamiczne tworzenie i wyładowywanie światów może być ograniczone przez serwer;
 * wtedy start zgłasza błąd i nic nie zmienia w głównym świecie.
 */
public final class WorldCloneManager {

    /** Pliki, których NIE kopiujemy – blokada sesji i UUID świata muszą być unikalne dla każdej instancji. */
    private static final Set<String> SKIP = Set.of("session.lock", "uid.dat");
    private static final String PREFIX = "world_event_";

    private final EventForgePlugin plugin;

    public WorldCloneManager(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    /** Kopiuje {@code templateWorldName} do folderu {@code instanceWorldName} i ładuje go. */
    public CompletableFuture<World> create(String templateWorldName, String instanceWorldName) {
        CompletableFuture<World> result = new CompletableFuture<>();
        Tasks.global(plugin, () -> {
            World loaded = Bukkit.getWorld(templateWorldName);
            if (loaded != null) {
                loaded.save(); // zrzut stanu na dysk przed kopiowaniem
            }
            Path source = Bukkit.getWorldContainer().toPath().resolve(templateWorldName);
            Path target = Bukkit.getWorldContainer().toPath().resolve(instanceWorldName);
            Tasks.async(plugin, () -> {
                try {
                    copyTree(source, target);
                } catch (IOException ex) {
                    deleteQuietly(target);
                    result.completeExceptionally(ex);
                    return;
                }
                Tasks.global(plugin, () -> {
                    try {
                        World world = Bukkit.createWorld(new WorldCreator(instanceWorldName));
                        if (world == null) {
                            throw new IllegalStateException("Bukkit nie zwrócił świata " + instanceWorldName);
                        }
                        result.complete(world);
                    } catch (RuntimeException ex) {
                        result.completeExceptionally(ex);
                    }
                });
            });
        });
        return result;
    }

    /** Teleportuje wszystkich z eventu poza świat (zrobi to EventManager), tu wyładowujemy i usuwamy pliki. */
    public CompletableFuture<Void> destroy(World world) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Tasks.global(plugin, () -> {
            Path folder = world.getWorldFolder().toPath();
            boolean unloaded = Bukkit.unloadWorld(world, false);
            if (!unloaded) {
                result.completeExceptionally(new IllegalStateException("Nie udało się wyładować " + world.getName()));
                return;
            }
            Tasks.async(plugin, () -> {
                deleteQuietly(folder);
                plugin.getLogger().info("Usunięto kopię świata eventu: " + folder.getFileName());
                result.complete(null);
            });
        });
        return result;
    }

    /** Po awarii w folderze mogą zostać światy world_event_*; Bukkit ładuje je przy starcie – usuwamy je. */
    public void cleanupLeftovers() {
        Tasks.global(plugin, () -> {
            for (World world : Bukkit.getWorlds()) {
                if (world.getName().startsWith(PREFIX)) {
                    Bukkit.unloadWorld(world, false);
                    Path folder = world.getWorldFolder().toPath();
                    Tasks.async(plugin, () -> deleteQuietly(folder));
                }
            }
        });
    }

    private static void copyTree(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) {
            throw new IOException("Brak folderu szablonu świata: " + source);
        }
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(dir)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (SKIP.contains(file.getFileName().toString())) {
                    return FileVisitResult.CONTINUE;
                }
                Files.copy(file, target.resolve(source.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void deleteQuietly(Path folder) {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(folder)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ex) {
                    plugin.getLogger().log(Level.WARNING, "Nie udało się usunąć " + p, ex);
                }
            });
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Błąd czyszczenia folderu " + folder, ex);
        }
    }
}
