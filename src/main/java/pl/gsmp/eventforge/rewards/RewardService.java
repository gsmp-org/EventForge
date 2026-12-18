package pl.gsmp.eventforge.rewards;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.config.EventTemplate;
import pl.gsmp.eventforge.core.Tasks;
import pl.gsmp.eventforge.events.EventInstance;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.scoring.EventScoreboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Rozliczenie eventu: wylicza nagrody (miejsca, progi, grupy) i wrzuca je do kolejki.
 * Wypłata nie wymaga, by gracz był online – MONEY/TOKENS/RANKING_POINTS/COMMAND działają po UUID.
 * Gracz offline odbiera je przy wejściu ({@link #deliverPending}), a online dostaje je od razu.
 */
public final class RewardService {

    private final EventForgePlugin plugin;

    public RewardService(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    /** Wywoływane po zakończeniu eventu (dowolny wątek). Zapisy idą w tle. */
    public void settle(EventInstance instance) {
        EventTemplate.Rewards rewards = instance.template().rewards();
        EventScoreboard board = instance.scoreboard();
        long now = System.currentTimeMillis();
        List<PendingReward> queue = new ArrayList<>();

        List<EventScoreboard.Row> topPlayers = board.ranking("PLAYER", 1000);
        for (EventTemplate.RewardTier tier : rewards.playerTiers()) {
            for (int rank = tier.from(); rank <= tier.to() && rank <= topPlayers.size(); rank++) {
                EventScoreboard.Row row = topPlayers.get(rank - 1);
                if (row.points() > 0) {
                    enqueue(queue, UUID.fromString(row.key()), instance, tier.entries(), now);
                }
            }
        }

        for (EventTemplate.PointThreshold threshold : rewards.playerThresholds()) {
            for (EventScoreboard.Row row : topPlayers) {
                if (row.points() >= threshold.points() && threshold.points() > 0) {
                    enqueue(queue, UUID.fromString(row.key()), instance, threshold.entries(), now);
                }
            }
        }

        // Nagrody grupowe (kraje) – każdy członek grupy dostaje nagrodę za miejsce grupy.
        List<EventScoreboard.Row> topGroups = board.ranking("GROUP", 1000);
        for (EventTemplate.RewardTier tier : rewards.groupTiers()) {
            for (int rank = tier.from(); rank <= tier.to() && rank <= topGroups.size(); rank++) {
                EventScoreboard.Row group = topGroups.get(rank - 1);
                if (group.points() <= 0) {
                    continue;
                }
                for (EventScoreboard.Participant member : board.participants()) {
                    if (group.key().equals(member.group())) {
                        enqueue(queue, member.uuid(), instance, tier.entries(), now);
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            return;
        }
        Set<UUID> recipients = new HashSet<>();
        queue.forEach(r -> recipients.add(r.player()));

        plugin.rewardRepository().insertAll(queue).thenRun(() -> {
            for (UUID uuid : recipients) {
                Player online = Bukkit.getPlayer(uuid);
                if (online != null) {
                    deliverPending(online.getUniqueId(), online.getName());
                }
            }
        });
        plugin.getLogger().info("Rozliczono event " + instance.id() + ": nagród w kolejce: " + queue.size());
    }

    private void enqueue(List<PendingReward> out, UUID player, EventInstance instance,
                         List<EventTemplate.RewardEntry> entries, long now) {
        for (EventTemplate.RewardEntry entry : entries) {
            out.add(new PendingReward(UUID.randomUUID().toString(), player, entry.type(), entry.amount(),
                    entry.command(), instance.id(), now));
        }
    }

    /**
     * Odbiera oczekujące nagrody gracza (przy wejściu i z /event rewards).
     * Zwraca liczbę nagród znalezionych w kolejce.
     */
    public CompletableFuture<Integer> deliverPending(UUID uuid, String name) {
        return plugin.rewardRepository().pendingFor(uuid).thenApply(list -> {
            for (PendingReward reward : list) {
                deliverOne(uuid, name, reward);
            }
            return list.size();
        });
    }

    private void deliverOne(UUID uuid, String name, PendingReward reward) {
        if (reward.type() == RewardType.MONEY && plugin.vault() == null) {
            // Zostaje w kolejce, aż pojawi się ekonomia.
            return;
        }
        plugin.rewardRepository().claim(reward.id(), System.currentTimeMillis()).thenAccept(claimed -> {
            if (!claimed) {
                return;
            }
            apply(uuid, name, reward);
        });
    }

    private void apply(UUID uuid, String name, PendingReward reward) {
        switch (reward.type()) {
            case MONEY -> Tasks.global(plugin, () -> {
                if (plugin.vault() != null) {
                    plugin.vault().deposit(Bukkit.getOfflinePlayer(uuid), reward.amount());
                }
            });
            case TOKENS -> plugin.tokens().give(uuid, name, (long) reward.amount());
            case RANKING_POINTS -> plugin.players().addRankingPoints(uuid, name, (long) reward.amount());
            case COMMAND -> {
                String command = reward.command() == null ? "" : reward.command().replace("%player%", name);
                if (!command.isBlank()) {
                    Tasks.global(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
                }
            }
        }

        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            LangManager lang = plugin.lang();
            String amount = reward.type() == RewardType.MONEY || reward.type() == RewardType.COMMAND
                    ? formatAmount(reward)
                    : String.valueOf((long) reward.amount());
            String typeName = lang.raw(lang.languageOf(online), "reward.type." + reward.type().name());
            Tasks.entity(plugin, online, () -> lang.sendTo(online,
                    "reward.received",
                    LangManager.p("amount", amount),
                    LangManager.p("type", typeName)), null);
        }
    }

    private String formatAmount(PendingReward reward) {
        if (reward.type() == RewardType.MONEY) {
            return String.format(java.util.Locale.ROOT, "%.0f %s", reward.amount(), plugin.settings().currencyName());
        }
        return "";
    }
}
