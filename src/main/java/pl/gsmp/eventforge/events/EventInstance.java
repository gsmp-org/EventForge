package pl.gsmp.eventforge.events;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import pl.gsmp.eventforge.config.EventTemplate;
import pl.gsmp.eventforge.scoring.EventScoreboard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Stan jednej uruchomionej instancji eventu (pamięć). Trwałe dane trafiają do bazy przez EventManager. */
public final class EventInstance {

    public enum State { RUNNING, FINISHING }

    /** Ostatni moment obecności gracza w strefie (KOTH). */
    public record Presence(long at) {
    }

    private final String id;
    private final EventTemplate template;
    private final String serverId;
    private final EventArea area;
    private final World world;
    private final Location spawn;
    private final long startedAt;
    private final long endsAt;
    private final boolean temporaryWorld;

    private final EventScoreboard scoreboard = new EventScoreboard();
    private final BlockChangeLog blockLog = new BlockChangeLog();
    private final Set<UUID> joined = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Location> returnLocations = new ConcurrentHashMap<>();
    private final Map<UUID, Presence> presence = new ConcurrentHashMap<>();
    private final BossBar bossBar = BossBar.bossBar(Component.empty(), 1.0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    private final AtomicReference<State> state = new AtomicReference<>(State.RUNNING);

    private volatile ScheduledTask tickTask;
    private volatile UUID bossId;

    public EventInstance(String id, EventTemplate template, String serverId, EventArea area, World world,
                         Location spawn, long startedAt, long endsAt, boolean temporaryWorld) {
        this.id = id;
        this.template = template;
        this.serverId = serverId;
        this.area = area;
        this.world = world;
        this.spawn = spawn;
        this.startedAt = startedAt;
        this.endsAt = endsAt;
        this.temporaryWorld = temporaryWorld;
    }

    public String id() { return id; }
    public EventTemplate template() { return template; }
    public String serverId() { return serverId; }
    public EventArea area() { return area; }
    public World world() { return world; }
    public Location spawn() { return spawn.clone(); }
    public long startedAt() { return startedAt; }
    public long endsAt() { return endsAt; }
    public boolean temporaryWorld() { return temporaryWorld; }
    public EventScoreboard scoreboard() { return scoreboard; }
    public BlockChangeLog blockLog() { return blockLog; }
    public BossBar bossBar() { return bossBar; }
    public Map<UUID, Location> returnLocations() { return returnLocations; }

    public boolean isRunning() {
        return state.get() == State.RUNNING;
    }

    /** Przechodzi w stan FINISHING; zwraca {@code false}, jeśli już się kończy. */
    public boolean beginFinish() {
        return state.compareAndSet(State.RUNNING, State.FINISHING);
    }

    public Set<UUID> joinedIds() {
        return new HashSet<>(joined);
    }

    public boolean isJoined(UUID uuid) {
        return joined.contains(uuid);
    }

    public void markJoined(UUID uuid) {
        joined.add(uuid);
    }

    public boolean markLeft(UUID uuid) {
        return joined.remove(uuid);
    }

    public void markPresence(UUID uuid, long now) {
        presence.put(uuid, new Presence(now));
    }

    /** Gracze obecni w strefie w ciągu ostatnich {@code maxAgeMillis} ms. */
    public Map<UUID, Presence> freshPresence(long now, long maxAgeMillis) {
        Map<UUID, Presence> fresh = new HashMap<>();
        presence.forEach((uuid, p) -> {
            if (now - p.at() <= maxAgeMillis) {
                fresh.put(uuid, p);
            }
        });
        return fresh;
    }

    /** Klucz „obozu” do liczenia przejęcia strefy: grupa, a dla gracza bez grupy – solo. */
    public String campKey(UUID uuid) {
        return scoreboard.participant(uuid)
                .map(p -> p.group() != null ? "G:" + p.group() : "S:" + p.uuid())
                .orElse("S:" + uuid);
    }

    public ScheduledTask tickTask() { return tickTask; }
    public void tickTask(ScheduledTask task) { this.tickTask = task; }

    public UUID bossId() { return bossId; }
    public void bossId(UUID id) { this.bossId = id; }
}
