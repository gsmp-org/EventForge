package pl.gsmp.eventforge.world;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import pl.gsmp.eventforge.core.Tasks;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/** Strefy (wycinki mapy) zapisane w zones.yml. Zapis na dysk odbywa się asynchronicznie. */
public final class ZoneManager {

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Zone> zones = new LinkedHashMap<>();

    public ZoneManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "zones.yml");
    }

    public synchronized void load() {
        zones.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("zones");
        if (root == null) {
            return;
        }
        for (String name : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(name);
            if (s == null) {
                continue;
            }
            zones.put(name.toLowerCase(), new Zone(name.toLowerCase(),
                    s.getString("world", "world"),
                    s.getInt("min-x"), s.getInt("min-z"),
                    s.getInt("max-x"), s.getInt("max-z")));
        }
        plugin.getLogger().info("Wczytano stref: " + zones.size());
    }

    public synchronized Optional<Zone> find(String name) {
        return Optional.ofNullable(zones.get(name.toLowerCase()));
    }

    public synchronized Map<String, Zone> all() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(zones));
    }

    /** Dodaje strefę i zapisuje plik w tle. Zwraca {@code false}, jeśli nazwa jest zajęta. */
    public synchronized boolean create(Zone zone) {
        if (zones.containsKey(zone.name())) {
            return false;
        }
        zones.put(zone.name(), zone);
        String content = serialize();
        Tasks.async(plugin, () -> {
            try {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Nie udało się zapisać zones.yml", ex);
            }
        });
        return true;
    }

    private String serialize() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Zone z : zones.values()) {
            String base = "zones." + z.name() + ".";
            yaml.set(base + "world", z.world());
            yaml.set(base + "min-x", z.minX());
            yaml.set(base + "min-z", z.minZ());
            yaml.set(base + "max-x", z.maxX());
            yaml.set(base + "max-z", z.maxZ());
        }
        return yaml.saveToString();
    }
}
