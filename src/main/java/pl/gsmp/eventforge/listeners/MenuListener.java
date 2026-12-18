package pl.gsmp.eventforge.listeners;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import pl.gsmp.eventforge.gui.RankingMenu;

/** Menu rankingu jest tylko do podglądu – blokujemy przenoszenie przedmiotów. */
public final class MenuListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof RankingMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof RankingMenu) {
            event.setCancelled(true);
        }
    }
}
