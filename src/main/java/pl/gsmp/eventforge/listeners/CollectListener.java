package pl.gsmp.eventforge.listeners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.events.EventInstance;

import java.util.Optional;

/** Punkty za zebranie celu (np. diamentów) w evencie, jeśli szablon go definiuje. */
public final class CollectListener implements Listener {

    private final EventForgePlugin plugin;

    public CollectListener(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<EventInstance> instance = plugin.eventManager().active().filter(EventInstance::isRunning);
        if (instance.isEmpty()) {
            return;
        }
        Material target = instance.get().template().scoring().collectMaterial();
        if (target == null || event.getItem().getItemStack().getType() != target) {
            return;
        }
        plugin.eventManager().onCollect(player);
    }
}
