package pl.gsmp.eventforge.listeners;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.core.Tasks;
import pl.gsmp.eventforge.events.EventInstance;

import java.util.Optional;
import java.util.UUID;

/**
 * Wejście/wyjście gracza: wczytanie ręcznego języka, odbiór zaległych nagród,
 * przeniesienie z zamkniętego świata eventu do świata domyślnego.
 */
public final class PlayerLifecycleListener implements Listener {

    private static final String EVENT_WORLD_PREFIX = "world_event_";

    private final EventForgePlugin plugin;

    public PlayerLifecycleListener(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        plugin.players().manualLanguage(uuid).thenAccept(manual ->
                manual.ifPresent(code -> plugin.lang().setManual(uuid, code)));

        plugin.rewards().deliverPending(uuid, player.getName());

        String worldName = player.getWorld().getName();
        if (worldName.startsWith(EVENT_WORLD_PREFIX) && !isActiveWorld(worldName)) {
            World fallback = Bukkit.getWorld(plugin.settings().fallbackWorld());
            if (fallback != null) {
                Location spawn = fallback.getSpawnLocation();
                Tasks.entity(plugin, player, () -> player.teleportAsync(spawn), () -> { });
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // Ręczny język trzymamy w pamięci tylko na czas sesji – przy wejściu wczyta się ponownie z bazy.
        plugin.lang().setManual(event.getPlayer().getUniqueId(), null);
    }

    private boolean isActiveWorld(String worldName) {
        Optional<EventInstance> active = plugin.eventManager().active();
        return active.isPresent() && active.get().world().getName().equals(worldName);
    }
}
