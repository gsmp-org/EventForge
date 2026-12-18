package pl.gsmp.eventforge.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.lang.LangManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** /lang <pl|en|auto> – ręczny wybór języka (zapisywany w bazie) lub powrót do wykrywania z klienta. */
public final class LangCommand implements CommandExecutor, TabCompleter {

    private final EventForgePlugin plugin;

    public LangCommand(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LangManager lang = plugin.lang();
        if (!(sender instanceof Player player)) {
            lang.send(sender, "player-only");
            return true;
        }
        String available = String.join(", ", lang.available().stream().sorted().toList());
        if (args.length == 0) {
            lang.sendTo(player, "lang.current",
                    LangManager.p("lang", lang.languageOf(player)),
                    LangManager.p("available", available));
            return true;
        }

        String code = args[0].toLowerCase(Locale.ROOT);
        if ("auto".equals(code)) {
            lang.setManual(player.getUniqueId(), null);
            plugin.players().saveLanguage(player.getUniqueId(), player.getName(), null);
            lang.sendTo(player, "lang.auto");
            return true;
        }
        if (!lang.available().contains(code)) {
            lang.sendTo(player, "lang.invalid", LangManager.p("available", available));
            return true;
        }
        lang.setManual(player.getUniqueId(), code);
        plugin.players().saveLanguage(player.getUniqueId(), player.getName(), code);
        lang.sendTo(player, "lang.changed", LangManager.p("lang", code));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>(plugin.lang().available().stream().sorted().toList());
        options.add("auto");
        return options.stream().filter(s -> s.startsWith(prefix)).collect(Collectors.toList());
    }
}
