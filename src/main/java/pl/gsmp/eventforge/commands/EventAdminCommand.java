package pl.gsmp.eventforge.commands;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.core.Tasks;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.world.Zone;

import java.util.List;
import java.util.Locale;

/** /eventadmin – start/stop eventów, strefy, połączenia BungeeCord, lista szablonów, przeładowanie. */
public final class EventAdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB = List.of("start", "stop", "createzone", "connect", "list", "reload");

    private final EventForgePlugin plugin;

    public EventAdminCommand(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LangManager lang = plugin.lang();
        if (args.length == 0) {
            lang.send(sender, "usage.eventadmin");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                if (args.length < 2) {
                    lang.send(sender, "usage.eventadmin");
                    return true;
                }
                boolean joinAll = args.length >= 3 && args[2].equalsIgnoreCase("all");
                plugin.eventManager().start(sender, args[1], joinAll);
            }
            case "stop" -> plugin.eventManager().stop(sender);
            case "createzone" -> createZone(sender, args);
            case "connect" -> connect(sender, args);
            case "list" -> {
                lang.send(sender, "admin.templates-header");
                plugin.templates().all().forEach(t -> lang.send(sender, "admin.template-entry",
                        LangManager.p("id", t.id()),
                        net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.parsed("name", t.displayName())));
            }
            case "reload" -> {
                plugin.reloadAll();
                lang.send(sender, "admin.reloaded");
            }
            default -> lang.send(sender, "usage.eventadmin");
        }
        return true;
    }

    /** Strefa = kwadrat o promieniu wokół pozycji gracza, zapisywany w zones.yml. */
    private void createZone(CommandSender sender, String[] args) {
        LangManager lang = plugin.lang();
        if (!(sender instanceof Player player)) {
            lang.send(sender, "player-only");
            return;
        }
        if (args.length < 2) {
            lang.send(sender, "zone.usage");
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        int radius = plugin.settings().defaultZoneRadius();
        if (args.length >= 3) {
            try {
                radius = Math.max(1, Math.min(5000, Integer.parseInt(args[2])));
            } catch (NumberFormatException ex) {
                lang.send(sender, "zone.usage");
                return;
            }
        }
        final int finalRadius = radius;
        Tasks.entity(plugin, player, () -> {
            Location center = player.getLocation();
            Zone zone = Zone.around(name, center, finalRadius);
            if (plugin.zones().create(zone)) {
                lang.sendTo(player, "zone.created",
                        LangManager.p("zone", name),
                        LangManager.p("world", zone.world()),
                        LangManager.p("radius", String.valueOf(finalRadius)));
            } else {
                lang.sendTo(player, "zone.exists");
            }
        }, () -> { });
    }

    private void connect(CommandSender sender, String[] args) {
        LangManager lang = plugin.lang();
        if (!plugin.bungee().enabled()) {
            lang.send(sender, "admin.bungee-disabled");
            return;
        }
        if (args.length < 2) {
            lang.send(sender, "usage.eventadmin");
            return;
        }
        String server = args[1];
        int count = 0;
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            Tasks.entity(plugin, p, () -> plugin.bungee().send(p, server), () -> { });
            count++;
        }
        lang.send(sender, "admin.bungee-sent",
                LangManager.p("count", String.valueOf(count)),
                LangManager.p("server", server));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUB.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return plugin.templates().all().stream().map(t -> t.id()).filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("start")) {
            return List.of("all");
        }
        return List.of();
    }
}
