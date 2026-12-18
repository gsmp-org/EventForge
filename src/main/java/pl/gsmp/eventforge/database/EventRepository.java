package pl.gsmp.eventforge.database;

import pl.gsmp.eventforge.scoring.EventScoreboard;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Historia eventów: instancje i wyniki punktowe (zapisy w tle, upsert). */
public final class EventRepository {

    private final Database db;

    public EventRepository(Database db) {
        this.db = db;
    }

    public CompletableFuture<Void> insertInstance(String id, String template, String serverId, long startedAt) {
        return db.<Void>async(c -> {
            Database.update(c,
                    "INSERT INTO ef_event_instances (id, template, server_id, status, started_at) VALUES (?, ?, ?, ?, ?)",
                    id, template, serverId, "RUNNING", startedAt);
            return null;
        });
    }

    public CompletableFuture<Void> finishInstance(String id, String status, long endedAt) {
        return db.<Void>async(c -> {
            Database.update(c, "UPDATE ef_event_instances SET status = ?, ended_at = ? WHERE id = ?",
                    status, endedAt, id);
            return null;
        });
    }

    /** Zapisuje absolutne sumy punktów (idempotentnie – ponowny zapis nadpisuje wartość). */
    public CompletableFuture<Void> upsertScores(String instanceId, List<EventScoreboard.Row> rows) {
        if (rows.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return db.<Void>async(c -> {
            for (EventScoreboard.Row row : rows) {
                int updated = Database.update(c,
                        "UPDATE ef_event_scores SET points = ?, display_name = ? WHERE instance_id = ? AND score_type = ? AND score_key = ?",
                        row.points(), row.name(), instanceId, row.type(), row.key());
                if (updated == 0) {
                    Database.update(c,
                            "INSERT INTO ef_event_scores (instance_id, score_type, score_key, display_name, points) VALUES (?, ?, ?, ?, ?)",
                            instanceId, row.type(), row.key(), row.name(), row.points());
                }
            }
            return null;
        });
    }

    /** Po restarcie serwera aktywne (RUNNING) wpisy tego serwera są przerwane. */
    public CompletableFuture<Void> recoverStale(String serverId) {
        return db.<Void>async(c -> {
            Database.update(c,
                    "UPDATE ef_event_instances SET status = 'ABORTED', ended_at = ? WHERE status = 'RUNNING' AND server_id = ?",
                    System.currentTimeMillis(), serverId);
            return null;
        });
    }
}
