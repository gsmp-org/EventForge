package pl.gsmp.eventforge.listeners;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.events.EventInstance;

import java.util.Optional;

/** Walka w evencie: PvP wg reguł, zabójstwa (punkty), boss, zachowanie ekwipunku. */
public final class CombatListener implements Listener {

    private final EventForgePlugin plugin;

    public CombatListener(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    private Optional<EventInstance> active() {
        return plugin.eventManager().active().filter(EventInstance::isRunning);
    }

    /**
     * PvP w strefie eventu zgodnie z regułą global-pvp. Priorytet HIGHEST, aby wygrać
     * z ochronami innych pluginów – tylko dla graczy, którzy są uczestnikami eventu.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        Optional<EventInstance> instance = active();
        if (instance.isEmpty()) {
            return;
        }
        EventInstance inst = instance.get();
        if (!inst.isJoined(victim.getUniqueId()) || !inst.isJoined(attacker.getUniqueId())) {
            return;
        }
        if (!inst.area().contains(victim.getLocation())) {
            return;
        }
        event.setCancelled(!inst.template().rules().globalPvp());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Optional<EventInstance> instance = active();
        if (instance.isEmpty()) {
            return;
        }
        EventInstance inst = instance.get();
        if (!inst.isJoined(victim.getUniqueId()) || !inst.area().contains(victim.getLocation())) {
            return;
        }
        if (inst.template().rules().keepInventory()) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
        Player killer = victim.getKiller();
        if (killer != null) {
            plugin.eventManager().onPlayerKill(killer, victim);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        Optional<EventInstance> instance = active();
        if (instance.isEmpty() || instance.get().bossId() == null) {
            return;
        }
        Entity entity = event.getEntity();
        if (!entity.getUniqueId().equals(instance.get().bossId())) {
            return;
        }
        plugin.eventManager().onBossDeath(entity.getUniqueId(), event.getEntity().getKiller());
    }

    private static Player attackerOf(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }
}
