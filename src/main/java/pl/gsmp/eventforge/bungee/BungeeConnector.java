package pl.gsmp.eventforge.bungee;

import org.bukkit.entity.Player;
import pl.gsmp.eventforge.EventForgePlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.logging.Level;

/**
 * Przenoszenie graczy na inny serwer przez proxy BungeeCord / Velocity (kanał "BungeeCord", komenda Connect).
 * Działa w trybie SHARED_SERVER, gdy eventowy pod-serwer ma wspólną bazę MySQL.
 */
public final class BungeeConnector {

    private static final String CHANNEL = "BungeeCord";

    private final EventForgePlugin plugin;

    public BungeeConnector(EventForgePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
    }

    public boolean enabled() {
        return plugin.settings().bungeeEnabled();
    }

    public void send(Player player, String server) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("Connect");
            out.writeUTF(server);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Nie udało się zbudować wiadomości Connect", ex);
            return;
        }
        player.sendPluginMessage(plugin, CHANNEL, bytes.toByteArray());
    }
}
