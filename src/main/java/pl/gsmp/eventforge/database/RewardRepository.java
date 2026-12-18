package pl.gsmp.eventforge.database;

import pl.gsmp.eventforge.rewards.PendingReward;
import pl.gsmp.eventforge.rewards.RewardType;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Kolejka nagród do odbioru. Wpis jest „zajmowany” atomowo ({@link #claim}), więc nie wypłaca się dwa razy. */
public final class RewardRepository {

    private final Database db;

    public RewardRepository(Database db) {
        this.db = db;
    }

    public CompletableFuture<Void> insertAll(List<PendingReward> rewards) {
        if (rewards.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return db.<Void>async(c -> {
            for (PendingReward r : rewards) {
                Database.update(c,
                        "INSERT INTO ef_pending_rewards (id, player_uuid, reward_type, amount, command, instance_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        r.id(), r.player().toString(), r.type().name(), r.amount(), r.command(), r.instanceId(), r.createdAt());
            }
            return null;
        });
    }

    public CompletableFuture<List<PendingReward>> pendingFor(UUID player) {
        return db.async(c -> Database.query(c,
                "SELECT id, player_uuid, reward_type, amount, command, instance_id, created_at FROM ef_pending_rewards WHERE player_uuid = ? AND delivered_at IS NULL ORDER BY created_at",
                rs -> new PendingReward(
                        rs.getString(1),
                        UUID.fromString(rs.getString(2)),
                        RewardType.valueOf(rs.getString(3)),
                        rs.getDouble(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getLong(7)),
                player.toString()));
    }

    /** Zwraca {@code true}, jeśli to wywołanie jako pierwsze oznaczyło nagrodę jako odebraną. */
    public CompletableFuture<Boolean> claim(String rewardId, long now) {
        return db.async(c -> Database.update(c,
                "UPDATE ef_pending_rewards SET delivered_at = ? WHERE id = ? AND delivered_at IS NULL",
                now, rewardId) > 0);
    }
}
