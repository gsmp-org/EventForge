package pl.gsmp.eventforge.world;

import org.bukkit.Location;

/** Prostopadłościan (w płaszczyźnie X/Z, bez ograniczenia Y) w jednym świecie – wycinek mapy pod event. */
public record Zone(String name, String world, int minX, int minZ, int maxX, int maxZ) {

    public static Zone around(String name, Location center, int radius) {
        int cx = center.getBlockX();
        int cz = center.getBlockZ();
        return new Zone(name, center.getWorld().getName(), cx - radius, cz - radius, cx + radius, cz + radius);
    }

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null || !location.getWorld().getName().equals(world)) {
            return false;
        }
        int x = location.getBlockX();
        int z = location.getBlockZ();
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public int centerX() {
        return (minX + maxX) / 2;
    }

    public int centerZ() {
        return (minZ + maxZ) / 2;
    }
}
