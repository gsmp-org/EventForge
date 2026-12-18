package pl.gsmp.eventforge.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import pl.gsmp.eventforge.EventForgePlugin;
import pl.gsmp.eventforge.events.EventInstance;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.scoring.EventScoreboard;

import java.util.List;
import java.util.UUID;

/**
 * Menu 3 × 9: górne 18 slotów – ranking graczy (głowy), rząd 3 – ranking grup (kraje),
 * ostatni slot – informacja. Menu jest tylko do podglądu (MenuListener blokuje kliknięcia).
 */
public final class RankingMenu implements InventoryHolder {

    private final Inventory inventory;

    private RankingMenu(EventForgePlugin plugin, String lang, EventInstance instance) {
        LangManager text = plugin.lang();
        this.inventory = Bukkit.createInventory(this, 27, text.component(lang, "ranking.title"));

        if (instance == null) {
            inventory.setItem(13, item(Material.BARRIER, text.component(lang, "event.info-none")));
            return;
        }

        List<EventScoreboard.Row> players = instance.scoreboard().ranking(EventScoreboard.PLAYER, 18);
        List<EventScoreboard.Row> groups = instance.scoreboard().ranking(EventScoreboard.GROUP, 8);

        if (players.isEmpty()) {
            inventory.setItem(4, item(Material.PAPER, text.component(lang, "ranking.empty")));
        }
        for (int i = 0; i < players.size(); i++) {
            EventScoreboard.Row row = players.get(i);
            inventory.setItem(i, skull(UUID.fromString(row.key()), text.component(lang, "ranking.player-entry",
                    LangManager.p("rank", String.valueOf(i + 1)),
                    LangManager.p("name", row.name()),
                    LangManager.p("points", String.valueOf(row.points())))));
        }
        for (int i = 0; i < groups.size(); i++) {
            EventScoreboard.Row row = groups.get(i);
            inventory.setItem(18 + i, item(Material.WHITE_BANNER, text.component(lang, "ranking.group-entry",
                    LangManager.p("rank", String.valueOf(i + 1)),
                    LangManager.p("name", row.name()),
                    LangManager.p("points", String.valueOf(row.points())))));
        }
        inventory.setItem(26, item(Material.BOOK, text.component(lang, "ranking.info-title",
                LangManager.p("event", instance.template().id()))));
    }

    /** Buduje menu rankingu dla aktywnego eventu (lub informacji o braku eventu, gdy {@code instance == null}). */
    public static RankingMenu create(EventForgePlugin plugin, String lang, EventInstance instance) {
        return new RankingMenu(plugin, lang, instance);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    private static ItemStack skull(UUID owner, Component name) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        if (stack.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
            meta.displayName(name);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static ItemStack item(Material material, Component name) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        stack.setItemMeta(meta);
        return stack;
    }
}
