package pl.gsmp.eventforge.rewards;

import java.util.UUID;

/** Nagroda oczekująca na odbiór (w kolejce w bazie). */
public record PendingReward(
        String id,
        UUID player,
        RewardType type,
        double amount,
        String command,
        String instanceId,
        long createdAt
) {
}
