package pl.gsmp.eventforge.api;

import org.bukkit.Location;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.events.EventInstance;
import pl.gsmp.eventforge.rewards.PendingReward;
import pl.gsmp.eventforge.rewards.RewardType;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Implementacja {@link EventForgeAPI} delegująca do menedżerów pluginu. */
public final class EventForgeApiImpl implements EventForgeAPI {

    private final EventForgePlugin plugin;

    public EventForgeApiImpl(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public CompletableFuture<Long> getTokens(UUID player) {
        return plugin.tokens().balance(player);
    }

    @Override
    public CompletableFuture<Void> giveTokens(UUID player, String name, long amount) {
        return plugin.tokens().give(player, name, amount);
    }

    @Override
    public CompletableFuture<Boolean> takeTokens(UUID player, long amount) {
        return plugin.tokens().take(player, amount);
    }

    @Override
    public CompletableFuture<Long> getRankingPoints(UUID player) {
        return plugin.players().rankingPoints(player);
    }

    @Override
    public CompletableFuture<Void> addRankingPoints(UUID player, String name, long amount) {
        return plugin.players().addRankingPoints(player, name, amount);
    }

    @Override
    public CompletableFuture<Void> queueReward(UUID player, RewardType type, double amount, String command) {
        PendingReward reward = new PendingReward(UUID.randomUUID().toString(), player, type, amount, command,
                "api", System.currentTimeMillis());
        return plugin.rewardRepository().insertAll(java.util.List.of(reward));
    }

    @Override
    public Optional<ActiveEventInfo> activeEvent() {
        return plugin.eventManager().active().map(EventForgeApiImpl::snapshot);
    }

    @Override
    public boolean addEventPoints(UUID player, long points) {
        return plugin.eventManager().addPoints(player, points);
    }

    @Override
    public boolean isTerritoryIgnored(Location location) {
        return plugin.eventManager().active()
                .filter(EventInstance::isRunning)
                .filter(i -> i.template().rules().ignoreTerritoryBorders())
                .map(i -> i.area().contains(location))
                .orElse(false);
    }

    private static ActiveEventInfo snapshot(EventInstance i) {
        return new ActiveEventInfo(
                i.id(),
                i.template().id(),
                i.template().type().name(),
                i.template().mode().name(),
                i.endsAt(),
                i.scoreboard().playerCount());
    }
}
