package pl.gsmp.eventforge.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wielojęzyczność. Język gracza to: ręczny wybór z bazy (/lang) albo, gdy go brak,
 * automatycznie język z ustawień klienta ({@code player.locale()}), z fallbackiem do języka domyślnego.
 * Teksty są w MiniMessage; zmienne podstawiane są jako {@code unparsed}, więc nie mogą wstrzyknąć tagów.
 */
public final class LangManager {

    private static final List<String> BUNDLED = List.of("pl", "en");

    private final JavaPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final Map<String, YamlConfiguration> bundles = new ConcurrentHashMap<>();
    /** Ręczny wybór języka gracza (załadowany z bazy lub ustawiony przez /lang). */
    private final Map<UUID, String> manual = new ConcurrentHashMap<>();
    private volatile String defaultLanguage = "en";

    public LangManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void load(String defaultLanguage) {
        for (String code : BUNDLED) {
            if (!new File(plugin.getDataFolder(), "lang/lang_" + code + ".yml").exists()) {
                plugin.saveResource("lang/lang_" + code + ".yml", false);
            }
        }
        bundles.clear();
        File[] files = new File(plugin.getDataFolder(), "lang").listFiles((dir, name) -> name.startsWith("lang_") && name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                String code = file.getName().substring(5, file.getName().length() - 4);
                bundles.put(code, YamlConfiguration.loadConfiguration(file));
            }
        }
        this.defaultLanguage = bundles.containsKey(defaultLanguage) ? defaultLanguage : "en";
    }

    public String defaultLanguage() {
        return defaultLanguage;
    }

    public Set<String> available() {
        return bundles.keySet();
    }

    /** Język wykryty z ustawień klienta, z fallbackiem do domyślnego. */
    public String detect(Player player) {
        String code = player.locale().getLanguage();
        return bundles.containsKey(code) ? code : defaultLanguage;
    }

    /** Ręczny wybór, a gdy go brak – język z klienta. */
    public String languageOf(Player player) {
        String manualChoice = manual.get(player.getUniqueId());
        return manualChoice != null ? manualChoice : detect(player);
    }

    public String languageOf(UUID uuid) {
        return manual.getOrDefault(uuid, defaultLanguage);
    }

    /** Ustawia ręczny wybór ({@code null} = automatycznie z klienta). */
    public void setManual(UUID uuid, String code) {
        if (code == null) {
            manual.remove(uuid);
        } else {
            manual.put(uuid, code);
        }
    }

    public boolean hasManual(UUID uuid) {
        return manual.containsKey(uuid);
    }

    public Component component(String lang, String key, TagResolver... resolvers) {
        String raw = raw(lang, key);
        List<TagResolver> all = new ArrayList<>();
        all.add(Placeholder.parsed("prefix", raw(lang, "prefix")));
        all.addAll(List.of(resolvers));
        return mini.deserialize(raw, TagResolver.resolver(all.toArray(TagResolver[]::new)));
    }

    /** Wysyła wiadomość w języku odbiorcy (gracz – jego język, konsola – domyślny). */
    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        if (sender instanceof Player player) {
            player.sendMessage(component(languageOf(player), key, resolvers));
        } else if (sender != null) {
            sender.sendMessage(component(defaultLanguage, key, resolvers));
        }
    }

    public void sendTo(Player player, String key, TagResolver... resolvers) {
        player.sendMessage(component(languageOf(player), key, resolvers));
    }

    /** Tekst surowy (MiniMessage) z fallbackiem: język -> domyślny -> sam klucz. */
    public String raw(String lang, String key) {
        YamlConfiguration bundle = bundles.get(lang);
        if (bundle != null && bundle.contains(key)) {
            return bundle.getString(key, key);
        }
        YamlConfiguration fallback = bundles.get(defaultLanguage);
        if (fallback != null && fallback.contains(key)) {
            return fallback.getString(key, key);
        }
        return key;
    }

    public static TagResolver p(String name, String value) {
        return Placeholder.unparsed(name, value == null ? "" : value);
    }
}
