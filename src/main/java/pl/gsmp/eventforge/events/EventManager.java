package pl.gsmp.eventforge.events;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.config.EventTemplate;
import pl.gsmp.eventforge.core.Tasks;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.scoring.EventScoreboard;
import pl.gsmp.eventforge.world.Zone;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;

/**
 * Orkiestrator eventów: start (kopia świata lub strefa na żywo), tick co sekundę,
 * dołączanie/opuszczanie, punktacja, zakończenie (przywrócenie stanu + nagrody).
 *
 * <p>Współbieżność: stan aktywnej instancji jest w {@link AtomicReference}; wszystkie zmiany
 * położenia graczy idą przez EntityScheduler gracza, bloki przez RegionScheduler, a świat przez
 * GlobalRegionScheduler. Nic nie czeka na bazę – zapisy są asynchroniczne.</p>
 */
public final class EventManager {

    /** Gracz uznawany za obecnego w strefie, jeśli był tam w ciągu tylu ms (KOTH). */
    private static final long PRESENCE_MAX_AGE_MS = 2_500L;

    private final EventForgePlugin plugin;
    private final AtomicReference<EventInstance> active = new AtomicReference<>();
    private final AtomicBoolean preparing = new AtomicBoolean(false);
    private volatile String lastScheduleFire = "";
    private ScheduledTask scheduleTask;
    private ScheduledTask flushTask;

    public EventManager(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    public void startTimers() {
        scheduleTask = Tasks.globalRepeating(plugin, this::checkSchedules, 20L * 10);
        flushTask = Tasks.asyncRepeating(plugin, this::flushActive, plugin.settings().flushIntervalSeconds() * 1000L);
    }

    public Optional<EventInstance> active() {
        return Optional.ofNullable(active.get());
    }

    // ================================================================ start

    /**
     * Startuje event z szablonu. Dla WORLD_CLONE najpierw kopiuje świat w tle.
     *
     * @param joinAll {@code true} – wszyscy online gracze od razu dołączają
     */
    public void start(CommandSender sender, String templateId, boolean joinAll) {
        LangManager lang = plugin.lang();
        Optional<EventTemplate> found = plugin.templates().get(templateId);
        if (found.isEmpty()) {
            lang.send(sender, "event.no-template", LangManager.p("template", templateId));
            return;
        }
        EventTemplate template = found.get();

        if (template.mode() == WorldMode.SHARED_SERVER && !plugin.settings().mysql()) {
            plugin.getLogger().warning("Szablon " + template.id() + " (SHARED_SERVER) działa bez MySQL – "
                    + "wyniki i nagrody nie będą współdzielone między serwerami.");
        }

        EventInstance running = active.get();
        if (running != null) {
            lang.send(sender, "event.already-active", LangManager.p("event", running.template().id()));
            return;
        }
        if (!preparing.compareAndSet(false, true)) {
            lang.send(sender, "event.already-active", LangManager.p("event", "…"));
            return;
        }

        Zone zone = null;
        if (template.zoneName() != null) {
            Optional<Zone> found2 = plugin.zones().find(template.zoneName());
            if (found2.isEmpty()) {
                preparing.set(false);
                lang.send(sender, "event.zone-missing", LangManager.p("zone", template.zoneName()));
                return;
            }
            zone = found2.get();
        }
        final Zone finalZone = zone;
        String instanceId = newInstanceId(template.id());
        lang.send(sender, "event.preparing");

        if (template.mode() == WorldMode.WORLD_CLONE) {
            plugin.worldClones().create(template.templateWorld(), "world_event_" + instanceId)
                    .whenComplete((world, ex) -> {
                        if (ex != null || world == null) {
                            plugin.getLogger().log(Level.SEVERE, "Nie udało się przygotować świata eventu " + instanceId, ex);
                            preparing.set(false);
                            Tasks.global(plugin, () -> lang.send(sender, "event.world-failed"));
                            return;
                        }
                        Tasks.global(plugin, () -> activate(sender, template, instanceId, world, finalZone, joinAll, true));
                    });
        } else {
            Tasks.global(plugin, () -> {
                World world = Bukkit.getWorld(template.templateWorld());
                if (world == null) {
                    preparing.set(false);
                    lang.send(sender, "event.world-missing", LangManager.p("world", template.templateWorld()));
                    return;
                }
                activate(sender, template, instanceId, world, finalZone, joinAll, false);
            });
        }
    }

    private void activate(CommandSender sender, EventTemplate template, String instanceId, World world,
                          Zone zone, boolean joinAll, boolean temporaryWorld) {
        try {
            EventTemplate.Vec3 s = template.spawn();
            Location spawn = new Location(world, s.x(), s.y(), s.z());
            long now = System.currentTimeMillis();
            EventInstance instance = new EventInstance(
                    instanceId, template, plugin.settings().serverId(),
                    new EventArea(world.getName(), zone), world, spawn,
                    now, now + template.durationSeconds() * 1000L, temporaryWorld);

            active.set(instance);
            preparing.set(false);
            plugin.events().insertInstance(instanceId, template.id(), plugin.settings().serverId(), now);
            instance.tickTask(Tasks.globalRepeating(plugin, () -> tick(instance), 20L));

            if (template.boss() != null) {
                spawnBoss(instance, zone);
            }

            long minutes = template.durationSeconds() / 60L;
            for (Player p : Bukkit.getOnlinePlayers()) {
                plugin.lang().sendTo(p, "event.started",
                        Placeholder.parsed("event", template.displayName()),
                        LangManager.p("minutes", String.valueOf(minutes)));
            }
            plugin.getLogger().info("Start eventu " + instanceId + " (" + template.type() + ", " + template.mode() + ")");

            if (joinAll) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    join(p);
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Błąd startu eventu " + instanceId, ex);
            active.set(null);
            preparing.set(false);
            if (temporaryWorld) {
                plugin.worldClones().destroy(world);
            }
            if (sender != null) {
                plugin.lang().send(sender, "event.world-failed");
            }
        }
    }

    private void spawnBoss(EventInstance instance, Zone zone) {
        EventTemplate.Boss boss = instance.template().boss();
        double x = zone != null ? zone.centerX() + 0.5 : instance.spawn().getX();
        double z = zone != null ? zone.centerZ() + 0.5 : instance.spawn().getZ();
        Location at = new Location(instance.world(), x, instance.spawn().getY(), z);
        Tasks.atLocation(plugin, at, () -> {
            Entity entity = instance.world().spawnEntity(at, boss.type());
            entity.customName(MiniMessage.miniMessage().deserialize(boss.name()));
            entity.setCustomNameVisible(true);
            instance.bossId(entity.getUniqueId());
        });
        broadcast("event.boss-spawned");
    }

    // ================================================================ tick (wątek globalny, co sekundę)

    private void tick(EventInstance instance) {
        if (!instance.isRunning()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now >= instance.endsAt()) {
            finish(instance, "FINISHED", false);
            return;
        }
        updateBossBar(instance, now);

        if (instance.template().type() == EventType.KING_OF_THE_HILL) {
            awardHill(instance, now);
            // Sprawdzenie położenia każdego gracza odbywa się w jego wątku (EntityScheduler).
            for (UUID uuid : instance.joinedIds()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    Tasks.entity(plugin, p, () -> {
                        if (instance.area().contains(p.getLocation())) {
                            instance.markPresence(uuid, System.currentTimeMillis());
                        }
                    }, () -> { });
                }
            }
        }
    }

    /** KOTH: punkty tylko gdy w strefie jest dokładnie jeden „obóz” (kraj/gracz). Strefa sporna nie daje punktów. */
    private void awardHill(EventInstance instance, long now) {
        long points = instance.template().scoring().holdPointsPerSecond();
        if (points <= 0) {
            return;
        }
        Map<UUID, EventInstance.Presence> present = instance.freshPresence(now, PRESENCE_MAX_AGE_MS);
        if (present.isEmpty()) {
            return;
        }
        Set<String> camps = new HashSet<>();
        for (UUID uuid : present.keySet()) {
            camps.add(instance.campKey(uuid));
        }
        if (camps.size() != 1) {
            return;
        }
        for (UUID uuid : present.keySet()) {
            instance.scoreboard().addPoints(uuid, points);
        }
    }

    private void updateBossBar(EventInstance instance, long now) {
        long total = Math.max(1L, instance.endsAt() - instance.startedAt());
        long left = Math.max(0L, instance.endsAt() - now);
        instance.bossBar().progress(Math.max(0f, Math.min(1f, (float) left / total)));
        instance.bossBar().name(plugin.lang().component(plugin.lang().defaultLanguage(), "event.bossbar",
                Placeholder.parsed("event", instance.template().displayName()),
                LangManager.p("time", formatTime(left))));
    }

    // ================================================================ dołączanie

    /** Dołączenie gracza do aktywnego eventu. Można wywołać z dowolnego wątku. */
    public void join(Player player) {
        EventInstance instance = active.get();
        LangManager lang = plugin.lang();
        if (instance == null || !instance.isRunning()) {
            lang.sendTo(player, "event.not-active");
            return;
        }
        Tasks.entity(plugin, player, () -> {
            if (!instance.isRunning()) {
                return;
            }
            if (instance.isJoined(player.getUniqueId())) {
                lang.sendTo(player, "event.already-joined");
                return;
            }
            String group = plugin.countryProvider().groupOf(player).orElse(null);
            instance.scoreboard().register(player.getUniqueId(), player.getName(), group);
            instance.returnLocations().putIfAbsent(player.getUniqueId(), player.getLocation());
            instance.markJoined(player.getUniqueId());
            player.showBossBar(instance.bossBar());
            player.teleportAsync(instance.spawn());
            lang.sendTo(player, "event.joined");
        }, () -> { });
    }

    /** Opuszczenie eventu: gracz wraca na miejsce, a jego punkty zostają w rankingu. */
    public void leave(Player player) {
        EventInstance instance = active.get();
        LangManager lang = plugin.lang();
        if (instance == null) {
            lang.sendTo(player, "event.not-active");
            return;
        }
        Tasks.entity(plugin, player, () -> {
            if (!instance.markLeft(player.getUniqueId())) {
                lang.sendTo(player, "event.not-joined");
                return;
            }
            player.hideBossBar(instance.bossBar());
            Location back = instance.returnLocations().remove(player.getUniqueId());
            if (back != null) {
                player.teleportAsync(back);
            }
            lang.sendTo(player, "event.left");
        }, () -> { });
    }

    // ================================================================ punktacja

    /** Zabójstwo gracza (wywoływane w wątku regionu ofiary). */
    public void onPlayerKill(Player killer, Player victim) {
        EventInstance instance = active.get();
        if (instance == null || !instance.isRunning() || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        if (!instance.isJoined(killer.getUniqueId()) || !instance.isJoined(victim.getUniqueId())) {
            return;
        }
        if (!instance.area().contains(victim.getLocation())) {
            return;
        }
        long points = instance.template().scoring().killPoints();
        if (points <= 0) {
            return;
        }
        instance.scoreboard().addPoints(killer.getUniqueId(), points);
        Tasks.entity(plugin, killer, () -> plugin.lang().sendTo(killer, "event.kill",
                LangManager.p("points", String.valueOf(points))), () -> { });
    }

    /** Śmierć bossa – jeśli to boss tej instancji, a zabójca jest uczestnikiem, przyznajemy punkty. */
    public void onBossDeath(UUID entityId, Player killer) {
        EventInstance instance = active.get();
        if (instance == null || killer == null || entityId == null || !entityId.equals(instance.bossId())) {
            return;
        }
        long points = instance.template().scoring().bossPoints();
        if (points <= 0 || !instance.isJoined(killer.getUniqueId())) {
            return;
        }
        instance.scoreboard().addPoints(killer.getUniqueId(), points);
        Tasks.entity(plugin, killer, () -> plugin.lang().sendTo(killer, "event.boss-kill",
                LangManager.p("points", String.valueOf(points))), () -> { });
    }

    /** Zebranie celu (wywoływane w wątku gracza). */
    public void onCollect(Player player) {
        EventInstance instance = active.get();
        if (instance == null || !instance.isRunning() || !instance.isJoined(player.getUniqueId())) {
            return;
        }
        long points = instance.template().scoring().collectPoints();
        if (points <= 0 || !instance.area().contains(player.getLocation())) {
            return;
        }
        instance.scoreboard().addPoints(player.getUniqueId(), points);
        plugin.lang().sendTo(player, "event.collect", LangManager.p("points", String.valueOf(points)));
    }

    /** Dla EventForgeAPI: dodaje punkty graczowi w aktywnym evencie. */
    public boolean addPoints(UUID uuid, long points) {
        EventInstance instance = active.get();
        if (instance == null || !instance.isRunning() || !instance.isJoined(uuid)) {
            return false;
        }
        instance.scoreboard().addPoints(uuid, points);
        return true;
    }

    // ================================================================ zakończenie

    public void stop(CommandSender sender) {
        EventInstance instance = active.get();
        if (instance == null) {
            plugin.lang().send(sender, "event.not-active");
            return;
        }
        finish(instance, "STOPPED", true);
    }

    /**
     * Kończy instancję: wyrzuca graczy, przywraca bloki, zapisuje wyniki i zleca nagrody.
     * Może być wywołane z dowolnego wątku; idempotentne (drugie wywołanie nic nie robi).
     */
    private void finish(EventInstance instance, String dbStatus, boolean manual) {
        if (!instance.beginFinish()) {
            return;
        }
        active.compareAndSet(instance, null);
        ScheduledTask task = instance.tickTask();
        if (task != null) {
            task.cancel();
        }

        List<CompletableFuture<Void>> returns = new ArrayList<>();
        for (UUID uuid : instance.joinedIds()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                returns.add(sendBack(p, instance));
            }
        }

        if (instance.template().rules().restoreBlocks()) {
            instance.blockLog().restoreAll(plugin);
        }

        plugin.rewards().settle(instance);
        plugin.events().finishInstance(instance.id(), dbStatus, System.currentTimeMillis());
        plugin.events().upsertScores(instance.id(), instance.scoreboard().snapshot());

        broadcast(manual ? "event.stopped" : "event.ended", Placeholder.parsed("event", instance.template().displayName()));

        CompletableFuture.allOf(returns.toArray(CompletableFuture<?>[]::new))
                .orTimeout(30, TimeUnit.SECONDS)
                .whenComplete((v, ex) -> {
                    if (instance.temporaryWorld()) {
                        plugin.worldClones().destroy(instance.world()).whenComplete((r, e2) -> {
                            if (e2 != null) {
                                plugin.getLogger().log(Level.WARNING, "Nie udało się usunąć świata eventu " + instance.id(), e2);
                            }
                        });
                    }
                });
    }

    private CompletableFuture<Void> sendBack(Player player, EventInstance instance) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Tasks.entity(plugin, player, () -> {
            player.hideBossBar(instance.bossBar());
            Location back = instance.returnLocations().remove(player.getUniqueId());
            if (back == null) {
                World fallback = Bukkit.getWorld(plugin.settings().fallbackWorld());
                back = fallback == null ? null : fallback.getSpawnLocation();
            }
            if (back == null) {
                done.complete(null);
                return;
            }
            player.teleportAsync(back).whenComplete((ok, ex) -> done.complete(null));
        }, () -> done.complete(null));
        return done;
    }

    /** Wyłączenie serwera w trakcie eventu: stan zapisujemy jako ABORTED (bez nagród). */
    public void shutdown() {
        if (scheduleTask != null) {
            scheduleTask.cancel();
        }
        if (flushTask != null) {
            flushTask.cancel();
        }
        EventInstance instance = active.getAndSet(null);
        if (instance == null || !instance.beginFinish()) {
            return;
        }
        ScheduledTask task = instance.tickTask();
        if (task != null) {
            task.cancel();
        }
        try {
            plugin.events().finishInstance(instance.id(), "ABORTED", System.currentTimeMillis()).get(5, TimeUnit.SECONDS);
            plugin.events().upsertScores(instance.id(), instance.scoreboard().snapshot()).get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Nie udało się zapisać stanu eventu przy wyłączaniu", ex);
        }
    }

    // ================================================================ harmonogram i pomocnicze

    /** Co 10 s sprawdza godziny z harmonogramu (HH:mm, strefa czasowa serwera); każda minuta startuje raz. */
    private void checkSchedules() {
        if (active.get() != null || preparing.get()) {
            return;
        }
        LocalTime now = LocalTime.now();
        String hhmm = String.format("%02d:%02d", now.getHour(), now.getMinute());
        if (hhmm.equals(lastScheduleFire)) {
            return;
        }
        for (EventTemplate template : plugin.templates().all()) {
            if (template.schedule().contains(hhmm)) {
                lastScheduleFire = hhmm;
                start(Bukkit.getConsoleSender(), template.id(), false);
                return;
            }
        }
    }

    /** Zapis punktów w tle (write-behind): tylko zmienione wiersze. */
    private void flushActive() {
        EventInstance instance = active.get();
        if (instance == null) {
            return;
        }
        List<EventScoreboard.Row> rows = instance.scoreboard().drainDirty();
        if (!rows.isEmpty()) {
            plugin.events().upsertScores(instance.id(), rows);
        }
    }

    private void broadcast(String key, TagResolver... resolvers) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.lang().sendTo(p, key, resolvers);
        }
        Bukkit.getConsoleSender().sendMessage(plugin.lang().component(plugin.lang().defaultLanguage(), key, resolvers));
    }

    private static String newInstanceId(String templateId) {
        String suffix = Long.toString(System.currentTimeMillis(), 36) + Integer.toString(ThreadLocalRandom.current().nextInt(36 * 36), 36);
        return templateId + "-" + suffix;
    }

    private static String formatTime(long millis) {
        long totalSeconds = millis / 1000L;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
}
