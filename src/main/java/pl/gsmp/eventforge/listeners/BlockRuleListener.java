package pl.gsmp.eventforge.listeners;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.events.EventInstance;
import pl.gsmp.eventforge.events.WorldMode;

import java.util.Optional;

/**
 * Ochrona przed griefem w strefie eventu (allow-block-break: false) oraz zapamiętywanie
 * oryginalnych bloków do przywrócenia (restore-blocks: true) w trybach LIVE_ZONE / SHARED_SERVER.
 * W WORLD_CLONE świat i tak jest usuwany po evencie, więc nic nie zapisujemy.
 */
public final class BlockRuleListener implements Listener {

    private final EventForgePlugin plugin;

    public BlockRuleListener(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    private Optional<EventInstance> active() {
        return plugin.eventManager().active().filter(EventInstance::isRunning);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent event) {
        Optional<EventInstance> instance = active();
        if (instance.isEmpty()) {
            return;
        }
        EventInstance inst = instance.get();
        var location = event.getBlock().getLocation();
        if (!inst.area().contains(location)) {
            return;
        }
        if (!inst.template().rules().allowBlockBreak()) {
            event.setCancelled(true);
            plugin.lang().sendTo(event.getPlayer(), "event.block-denied");
            return;
        }
        if (shouldRecord(inst)) {
            inst.blockLog().recordOriginal(location, event.getBlock().getBlockData());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent event) {
        Optional<EventInstance> instance = active();
        if (instance.isEmpty()) {
            return;
        }
        EventInstance inst = instance.get();
        var location = event.getBlockPlaced().getLocation();
        if (!inst.area().contains(location)) {
            return;
        }
        if (!inst.template().rules().allowBlockBreak()) {
            event.setCancelled(true);
            plugin.lang().sendTo(event.getPlayer(), "event.block-denied");
            return;
        }
        if (shouldRecord(inst)) {
            var replaced = event.getBlockReplacedState();
            inst.blockLog().recordOriginal(replaced.getLocation(), replaced.getBlockData());
        }
    }

    private static boolean shouldRecord(EventInstance inst) {
        return inst.template().rules().restoreBlocks() && inst.template().mode() != WorldMode.WORLD_CLONE;
    }
}
