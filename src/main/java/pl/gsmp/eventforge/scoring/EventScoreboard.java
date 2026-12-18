package pl.gsmp.eventforge.scoring;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Punktacja jednego eventu w pamięci (szybki odczyt i zapis z wielu wątków regionów).
 * Punkty są liczone indywidualnie (gracz) i grupowo (kraj/gildia) jednocześnie.
 * Zmiany są oznaczane jako „brudne” i zapisywane w tle przez {@link #drainDirty()}.
 */
public final class EventScoreboard {

    public static final String PLAYER = "PLAYER";
    public static final String GROUP = "GROUP";

    /** Uczestnik eventu. {@code group} może być {@code null}, gdy gracz nie należy do kraju. */
    public record Participant(UUID uuid, String name, String group) {
    }

    /** Wiersz rankingu / zapisu: {@code type} = PLAYER lub GROUP, {@code key} = UUID lub nazwa grupy. */
    public record Row(String type, String key, String name, long points) {
    }

    private static final class Score {
        final String type;
        final String key;
        volatile String name;
        final AtomicLong points = new AtomicLong();
        final AtomicBoolean dirty = new AtomicBoolean(false);

        Score(String type, String key, String name) {
            this.type = type;
            this.key = key;
            this.name = name;
        }

        void add(long delta) {
            points.addAndGet(delta);
            dirty.set(true);
        }

        Row toRow() {
            return new Row(type, key, name, points.get());
        }
    }

    private final Map<UUID, Participant> participants = new ConcurrentHashMap<>();
    private final Map<UUID, Score> players = new ConcurrentHashMap<>();
    private final Map<String, Score> groups = new ConcurrentHashMap<>();

    /** Rejestruje gracza jako uczestnika (lub aktualizuje jego grupę/nazwę). */
    public void register(UUID uuid, String name, String group) {
        participants.put(uuid, new Participant(uuid, name, group));
        players.computeIfAbsent(uuid, k -> new Score(PLAYER, k.toString(), name)).name = name;
        if (group != null) {
            groups.computeIfAbsent(group, g -> new Score(GROUP, g, g));
        }
    }

    public Optional<Participant> participant(UUID uuid) {
        return Optional.ofNullable(participants.get(uuid));
    }

    public Collection<Participant> participants() {
        return participants.values();
    }

    public boolean isParticipant(UUID uuid) {
        return participants.containsKey(uuid);
    }

    /** Dodaje punkty graczowi i (jeśli ma grupę) jego grupie. */
    public void addPoints(UUID uuid, long points) {
        Participant p = participants.get(uuid);
        if (p == null || points <= 0) {
            return;
        }
        Score playerScore = players.get(uuid);
        if (playerScore != null) {
            playerScore.add(points);
        }
        if (p.group() != null) {
            Score groupScore = groups.get(p.group());
            if (groupScore != null) {
                groupScore.add(points);
            }
        }
    }

    public long playerPoints(UUID uuid) {
        Score s = players.get(uuid);
        return s == null ? 0L : s.points.get();
    }

    public long groupPoints(String group) {
        Score s = groups.get(group);
        return s == null ? 0L : s.points.get();
    }

    /** Ranking malejąco po punktach. {@code type} = PLAYER lub GROUP. */
    public List<Row> ranking(String type, int limit) {
        Collection<Score> source = PLAYER.equals(type) ? players.values() : groups.values();
        List<Row> rows = new ArrayList<>();
        for (Score s : source) {
            rows.add(s.toRow());
        }
        rows.sort(Comparator.comparingLong(Row::points).reversed().thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER));
        return rows.size() > limit ? rows.subList(0, limit) : rows;
    }

    /** Wiersze zmienione od ostatniego wywołania (zerują flagę). */
    public List<Row> drainDirty() {
        List<Row> rows = new ArrayList<>();
        for (Score s : players.values()) {
            if (s.dirty.getAndSet(false)) {
                rows.add(s.toRow());
            }
        }
        for (Score s : groups.values()) {
            if (s.dirty.getAndSet(false)) {
                rows.add(s.toRow());
            }
        }
        return rows;
    }

    /** Pełny stan (do zapisu końcowego). */
    public List<Row> snapshot() {
        List<Row> rows = new ArrayList<>();
        players.values().forEach(s -> rows.add(s.toRow()));
        groups.values().forEach(s -> rows.add(s.toRow()));
        return rows;
    }

    public int playerCount() {
        return participants.size();
    }
}
