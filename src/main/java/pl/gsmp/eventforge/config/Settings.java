package pl.gsmp.eventforge.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Locale;

/** Ustawienia z config.yml, odczytywane przy starcie i przy przeładowaniu. */
public record Settings(
        String serverId,
        String defaultLanguage,
        String fallbackWorld,
        String storageType,
        String sqliteFile,
        String mysqlHost,
        int mysqlPort,
        String mysqlDatabase,
        String mysqlUser,
        String mysqlPassword,
        String mysqlParams,
        int poolSize,
        int flushIntervalSeconds,
        String currencyName,
        String countryProvider,
        int defaultZoneRadius,
        boolean bungeeEnabled
) {

    public static Settings load(FileConfiguration c) {
        return new Settings(
                c.getString("server-id", "smp-main"),
                c.getString("default-language", "pl").toLowerCase(Locale.ROOT),
                c.getString("fallback-world", "world"),
                c.getString("storage.type", "sqlite").toLowerCase(Locale.ROOT),
                c.getString("storage.sqlite-file", "data/eventforge.db"),
                c.getString("storage.mysql.host", "127.0.0.1"),
                c.getInt("storage.mysql.port", 3306),
                c.getString("storage.mysql.database", "eventforge"),
                c.getString("storage.mysql.username", "eventforge"),
                c.getString("storage.mysql.password", ""),
                c.getString("storage.mysql.params", ""),
                Math.max(2, c.getInt("storage.pool-size", 8)),
                Math.max(1, c.getInt("storage.flush-interval-seconds", 5)),
                c.getString("economy.currency-name", "G$"),
                c.getString("scoring.country-provider", "team").toLowerCase(Locale.ROOT),
                Math.max(1, c.getInt("zones.default-radius", 100)),
                c.getBoolean("bungee.enabled", false)
        );
    }

    public boolean mysql() {
        return "mysql".equals(storageType);
    }
}
