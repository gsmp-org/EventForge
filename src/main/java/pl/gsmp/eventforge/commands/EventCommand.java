package pl.gsmp.eventforge.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.core.Tasks;
import pl.gsmp.eventforge.events.EventInstance;
import pl.gsmp.eventforge.gui.RankingMenu;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.scoring.EventScoreboard;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** /event – informacje, ranking (GUI), dołączanie/opuszczanie i odbiór nagród. */
public final class EventCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB = List.of("info", "top", "join", "leave", "rewards");

    private final EventForgePlugin plugin;

    public EventCommand(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LangManager lang = plugin.lang();
        if (!(sender instanceof Player player)) {
            lang.send(sender, "player-only");
            return true;
        }
        if (args.length == 0) {
            openRanking(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "info" -> showInfo(player);
            case "top" -> showTop(player);
            case "join" -> plugin.eventManager().join(player);
            case "leave" -> plugin.eventManager().leave(player);
            case "rewards" -> plugin.rewards().deliverPending(player.getUniqueId(), player.getName())
                    .thenAccept(count -> {
                        if (count == 0) {
                            Tasks.entity(plugin, player, () -> lang.sendTo(player, "reward.none"), () -> { });
                        }
                    });
            default -> lang.sendTo(player, "usage.event");
        }
        return true;
    }

    private void openRanking(Player player) {
        Optional<EventInstance> active = plugin.eventManager().active();
        String language = plugin.lang().languageOf(player);
        Tasks.entity(plugin, player, () -> {
            RankingMenu menu = RankingMenu.create(plugin, language, active.orElse(null));
            player.openInventory(menu.getInventory());
        }, () -> { });
    }

    private void showInfo(Player player) {
        LangManager lang = plugin.lang();
        Optional<EventInstance> active = plugin.eventManager().active().filter(EventInstance::isRunning);
        if (active.isEmpty()) {
            lang.sendTo(player, "event.info-none");
            return;
        }
        EventInstance i = active.get();
        long left = Math.max(0, i.endsAt() - System.currentTimeMillis()) / 1000L;
        lang.sendTo(player, "event.info",
                net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.parsed("event", i.template().displayName()),
                LangManager.p("type", i.template().type().name()),
                LangManager.p("time", String.format(Locale.ROOT, "%02d:%02d", left / 60, left % 60)),
                LangManager.p("players", String.valueOf(i.scoreboard().playerCount())));
    }

    private void showTop(Player player) {
        LangManager lang = plugin.lang();
        Optional<EventInstance> active = plugin.eventManager().active().filter(EventInstance::isRunning);
        if (active.isEmpty()) {
            lang.sendTo(player, "event.info-none");
            return;
        }
        lang.sendTo(player, "ranking.top-header");
        List<EventScoreboard.Row> rows = active.get().scoreboard().ranking(EventScoreboard.PLAYER, 10);
        if (rows.isEmpty()) {
            lang.sendTo(player, "ranking.empty");
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            EventScoreboard.Row row = rows.get(i);
            lang.sendTo(player, "ranking.player-entry",
                    LangManager.p("rank", String.valueOf(i + 1)),
                    LangManager.p("name", row.name()),
                    LangManager.p("points", String.valueOf(row.points())));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUB.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
