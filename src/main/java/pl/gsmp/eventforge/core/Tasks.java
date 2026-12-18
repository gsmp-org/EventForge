package pl.gsmp.eventforge.core;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;

/**
 * Jedyne miejsce, w którym plugin planuje pracę. Zamiast BukkitScheduler (globalny tick
 * wątku głównego, niebezpieczny na Folia) używamy schedulerów zgodnych z regionami:
 * <ul>
 *   <li>{@link #atLocation} – kod dotykający bloków/encji w konkretnym miejscu (RegionScheduler),</li>
 *   <li>{@link #entity} – kod dotykający gracza/encji (EntityScheduler),</li>
 *   <li>{@link #global} – stan globalny pluginu, np. tworzenie/usuwanie światów (GlobalRegionScheduler),</li>
 *   <li>{@link #async} – I/O, kopiowanie plików, zapisy do bazy (AsyncScheduler).</li>
 * </ul>
 */
public final class Tasks {

    private Tasks() {
    }

    public static void global(Plugin plugin, Runnable task) {
        Bukkit.getGlobalRegionScheduler().execute(plugin, task);
    }

    public static void atLocation(Plugin plugin, Location location, Runnable task) {
        Bukkit.getRegionScheduler().execute(plugin, location, task);
    }

    /**
     * Uruchamia zadanie w wątku regionu, w którym znajduje się encja.
     * {@code retired} jest wywoływane, gdy encja zniknęła zanim zadanie mogło się wykonać.
     */
    public static void entity(Plugin plugin, Entity entity, Runnable task, Runnable retired) {
        entity.getScheduler().run(plugin, t -> task.run(), retired);
    }

    public static void async(Plugin plugin, Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }

    public static ScheduledTask globalRepeating(Plugin plugin, Runnable task, long periodTicks) {
        return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> task.run(), periodTicks, periodTicks);
    }

    public static ScheduledTask asyncRepeating(Plugin plugin, Runnable task, long periodMillis) {
        return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> task.run(), periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }
}
