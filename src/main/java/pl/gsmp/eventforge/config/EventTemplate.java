package pl.gsmp.eventforge.config;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import pl.gsmp.eventforge.events.EventType;
import pl.gsmp.eventforge.events.WorldMode;
import pl.gsmp.eventforge.rewards.RewardType;

import java.util.List;

/**
 * Niezmienny szablon eventu wczytany z events.yml.
 */
public record EventTemplate(
        String id,
        String displayName,
        EventType type,
        WorldMode mode,
        int durationSeconds,
        String templateWorld,
        String zoneName,
        Vec3 spawn,
        Rules rules,
        Scoring scoring,
        Boss boss,
        Rewards rewards,
        List<String> schedule
) {

    public record Vec3(double x, double y, double z) {
    }

    public record Rules(
            boolean ignoreTerritoryBorders,
            boolean globalPvp,
            boolean allowBlockBreak,
            boolean restoreBlocks,
            boolean keepInventory
    ) {
    }

    public record Scoring(
            long killPoints,
            long holdPointsPerSecond,
            long bossPoints,
            long collectPoints,
            Material collectMaterial
    ) {
    }

    public record Boss(EntityType type, String name) {
    }

    public record Rewards(
            List<RewardTier> playerTiers,
            List<PointThreshold> playerThresholds,
            List<RewardTier> groupTiers
    ) {
    }

    /** Nagroda za miejsca od {@code from} do {@code to} (włącznie). */
    public record RewardTier(int from, int to, List<RewardEntry> entries) {
    }

    /** Nagroda dla każdego, kto zdobył co najmniej {@code points} punktów. */
    public record PointThreshold(long points, List<RewardEntry> entries) {
    }

    public record RewardEntry(RewardType type, double amount, String command) {
    }
}
