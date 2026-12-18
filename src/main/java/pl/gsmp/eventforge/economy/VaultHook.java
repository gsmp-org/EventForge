package pl.gsmp.eventforge.economy;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Most do Vault. Tworzony tylko, gdy Vault jest obecny – dzięki temu brak Vault nie powoduje
 * błędów ładowania klas. Gracz offline też może dostać wpłatę (Vault działa po OfflinePlayer).
 */
public final class VaultHook {

    private volatile Economy economy;

    /** @return {@code true}, gdy znaleziono dostawcę ekonomii. */
    public boolean hook() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        economy = rsp == null ? null : rsp.getProvider();
        return economy != null;
    }

    public boolean available() {
        return economy != null;
    }

    public void deposit(OfflinePlayer player, double amount) {
        Economy e = economy;
        if (e != null && amount > 0) {
            e.depositPlayer(player, amount);
        }
    }
}
