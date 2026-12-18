package pl.gsmp.eventforge.events;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;
import pl.gsmp.eventforge.core.Tasks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zapamiętuje PIERWSZY stan każdego bloku zmienionego w trakcie eventu (tryb LIVE_ZONE / SHARED_SERVER),
 * aby po zakończeniu przywrócić mapę. Przywracanie wykonuje każdy blok w swoim regionie (RegionScheduler).
 */
public final class BlockChangeLog {

    private record Entry(Location location, BlockData original) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /** Zapisuje oryginalny stan, jeśli blok nie został jeszcze zapisany. */
    public void recordOriginal(Location location, BlockData original) {
        String key = location.getWorld().getName() + ':' + location.getBlockX() + ':' + location.getBlockY() + ':' + location.getBlockZ();
        entries.putIfAbsent(key, new Entry(location.clone(), original));
    }

    public int size() {
        return entries.size();
    }

    /** Przywraca wszystkie zapisane bloki. Każdy zapis trafia do regionu właściwego dla danego bloku. */
    public void restoreAll(Plugin plugin) {
        for (Entry entry : entries.values()) {
            Tasks.atLocation(plugin, entry.location(), () ->
                    entry.location().getBlock().setBlockData(entry.original(), false));
        }
        entries.clear();
    }
}
