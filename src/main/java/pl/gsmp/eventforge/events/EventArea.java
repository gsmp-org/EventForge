package pl.gsmp.eventforge.events;

import org.bukkit.Location;
import pl.gsmp.eventforge.world.Zone;

/**
 * Obszar aktywnego eventu: cały świat (zone == null) albo strefa w tym świecie.
 * Sprawdzanie jest czysto arytmetyczne – bezpieczne z dowolnego wątku.
 */
public record EventArea(String worldName, Zone zone) {

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        if (!worldName.equals(location.getWorld().getName())) {
            return false;
        }
        return zone == null || zone.contains(location);
    }
}
