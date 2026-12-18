package pl.gsmp.eventforge.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;
import pl.gsmp.eventforge.events.EventType;
import pl.gsmp.eventforge.events.WorldMode;
import pl.gsmp.eventforge.rewards.RewardType;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/** Wczytuje szablony z events.yml. Błędny szablon jest pomijany z ostrzeżeniem, reszta działa dalej. */
public final class TemplateLoader {

    private final JavaPlugin plugin;
    private final Map<String, EventTemplate> templates = new LinkedHashMap<>();

    public TemplateLoader(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void load() {
        templates.clear();
        File file = new File(plugin.getDataFolder(), "events.yml");
        if (!file.exists()) {
            plugin.saveResource("events.yml", false);
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("templates");
        if (root == null) {
            plugin.getLogger().warning("events.yml nie zawiera sekcji 'templates'.");
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            try {
                EventTemplate template = parse(id, section);
                templates.put(id, template);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().log(Level.WARNING, "Pominięto szablon '" + id + "': " + ex.getMessage());
            }
        }
        plugin.getLogger().info("Wczytano szablonów eventów: " + templates.size());
    }

    public synchronized Optional<EventTemplate> get(String id) {
        return Optional.ofNullable(templates.get(id.toLowerCase(Locale.ROOT)));
    }

    public synchronized List<EventTemplate> all() {
        return Collections.unmodifiableList(new ArrayList<>(templates.values()));
    }

    // ---------------------------------------------------------------- parsowanie

    private static EventTemplate parse(String id, ConfigurationSection s) {
        EventType type = enumValue(EventType.class, s.getString("type", "WAR"), "type");
        WorldMode mode = enumValue(WorldMode.class, s.getString("mode", "WORLD_CLONE"), "mode");
        int duration = Math.max(60, s.getInt("duration-seconds", 1800));

        ConfigurationSection world = section(s, "world");
        String templateWorld = blankToNull(world.getString("template-world"));
        String zone = blankToNull(world.getString("zone"));
        EventTemplate.Vec3 spawn = readSpawn(section(world, "spawn"));

        if (templateWorld == null) {
            throw new IllegalArgumentException("brak world.template-world");
        }
        if (mode == WorldMode.LIVE_ZONE && zone == null) {
            throw new IllegalArgumentException("tryb LIVE_ZONE wymaga world.zone");
        }

        ConfigurationSection rules = section(s, "rules");
        EventTemplate.Rules rulesObj = new EventTemplate.Rules(
                rules.getBoolean("ignore-territory-borders", false),
                rules.getBoolean("global-pvp", false),
                rules.getBoolean("allow-block-break", false),
                rules.getBoolean("restore-blocks", false),
                rules.getBoolean("keep-inventory", false));

        ConfigurationSection scoring = section(s, "scoring");
        Material collect = null;
        String collectName = blankToNull(scoring.getString("collect-material"));
        if (collectName != null) {
            collect = Material.matchMaterial(collectName);
            if (collect == null) {
                throw new IllegalArgumentException("nieznany materiał collect-material: " + collectName);
            }
        }
        EventTemplate.Scoring scoringObj = new EventTemplate.Scoring(
                Math.max(0, scoring.getLong("kill-points", 0)),
                Math.max(0, scoring.getLong("hold-points-per-second", 0)),
                Math.max(0, scoring.getLong("boss-points", 0)),
                Math.max(0, scoring.getLong("collect-points", 0)),
                collect);

        EventTemplate.Boss boss = null;
        if (type == EventType.BOSS_HUNT) {
            ConfigurationSection bossSection = section(s, "boss");
            String entity = bossSection.getString("entity", "WITHER_SKELETON");
            EntityType entityType = enumValue(EntityType.class, entity, "boss.entity");
            if (!entityType.isAlive()) {
                throw new IllegalArgumentException("boss.entity musi być żyjącą encją");
            }
            boss = new EventTemplate.Boss(entityType, bossSection.getString("name", "<dark_red>Boss</dark_red>"));
        }

        ConfigurationSection rewardsSection = section(s, "rewards");
        EventTemplate.Rewards rewards = new EventTemplate.Rewards(
                parseTiers(rewardsSection.getMapList("players")),
                parseThresholds(rewardsSection.getMapList("player-thresholds")),
                parseTiers(rewardsSection.getMapList("groups")));

        return new EventTemplate(
                id,
                s.getString("display-name", id),
                type,
                mode,
                duration,
                templateWorld,
                zone,
                spawn,
                rulesObj,
                scoringObj,
                boss,
                rewards,
                s.getStringList("schedule"));
    }

    private static List<EventTemplate.RewardTier> parseTiers(List<Map<?, ?>> maps) {
        List<EventTemplate.RewardTier> out = new ArrayList<>();
        for (Map<?, ?> m : maps) {
            String ranks = String.valueOf(m.get("ranks"));
            int from;
            int to;
            if (ranks.contains("-")) {
                String[] parts = ranks.split("-", 2);
                from = Integer.parseInt(parts[0].trim());
                to = Integer.parseInt(parts[1].trim());
            } else {
                from = Integer.parseInt(ranks.trim());
                to = from;
            }
            out.add(new EventTemplate.RewardTier(from, to, parseEntries(m.get("entries"))));
        }
        return out;
    }

    private static List<EventTemplate.PointThreshold> parseThresholds(List<Map<?, ?>> maps) {
        List<EventTemplate.PointThreshold> out = new ArrayList<>();
        for (Map<?, ?> m : maps) {
            long points = m.get("points") instanceof Number n ? n.longValue() : 0L;
            out.add(new EventTemplate.PointThreshold(points, parseEntries(m.get("entries"))));
        }
        return out;
    }

    private static List<EventTemplate.RewardEntry> parseEntries(Object raw) {
        List<EventTemplate.RewardEntry> out = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    RewardType type = enumValue(RewardType.class, String.valueOf(m.get("type")), "reward.type");
                    double amount = m.get("amount") instanceof Number n ? n.doubleValue() : 0.0;
                    Object cmd = m.get("command");
                    out.add(new EventTemplate.RewardEntry(type, amount, cmd == null ? null : String.valueOf(cmd)));
                }
            }
        }
        return out;
    }

    private static EventTemplate.Vec3 readSpawn(ConfigurationSection s) {
        return new EventTemplate.Vec3(s.getDouble("x", 0.5), s.getDouble("y", 80.0), s.getDouble("z", 0.5));
    }

    /** Zwraca sekcję lub pustą (bez wartości), aby nie trzeba było sprawdzać null. */
    private static ConfigurationSection section(ConfigurationSection parent, String key) {
        ConfigurationSection s = parent.getConfigurationSection(key);
        return s != null ? s : new YamlConfiguration();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw, String field) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new IllegalArgumentException("nieprawidłowa wartość '" + raw + "' w polu " + field);
        }
    }
}
