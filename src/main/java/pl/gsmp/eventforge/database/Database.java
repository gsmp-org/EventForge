package pl.gsmp.eventforge.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;
import pl.gsmp.eventforge.config.Settings;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Pula połączeń HikariCP (SQLite lub MySQL) i pula wątków do operacji I/O.
 * Wszystkie zapytania z gry idą przez {@link #async} – wątek regionu nigdy nie czeka na bazę.
 */
public final class Database implements AutoCloseable {

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final Settings settings;
    private final ExecutorService executor;
    private HikariDataSource dataSource;

    public Database(JavaPlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
        int threads = settings.mysql() ? settings.poolSize() : 1;
        this.executor = Executors.newFixedThreadPool(Math.max(1, threads), r -> {
            Thread t = new Thread(r, "EventForge-DB");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() throws SQLException {
        HikariConfig cfg = new HikariConfig();
        cfg.setPoolName("EventForge-Pool");
        cfg.setConnectionTimeout(5_000);

        if (settings.mysql()) {
            cfg.setJdbcUrl(String.format("jdbc:mysql://%s:%d/%s%s",
                    settings.mysqlHost(), settings.mysqlPort(), settings.mysqlDatabase(), settings.mysqlParams()));
            cfg.setUsername(settings.mysqlUser());
            cfg.setPassword(settings.mysqlPassword());
            cfg.setMaximumPoolSize(settings.poolSize());
        } else {
            File file = new File(plugin.getDataFolder(), settings.sqliteFile());
            File parent = file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            cfg.setDriverClassName("org.sqlite.JDBC");
            cfg.setJdbcUrl("jdbc:sqlite:" + file.getAbsolutePath());
            // SQLite obsługuje jednego pisarza naraz – jedno połączenie + busy_timeout eliminuje błędy blokad.
            cfg.setMaximumPoolSize(1);
            cfg.setConnectionInitSql("PRAGMA busy_timeout = 5000");
        }

        dataSource = new HikariDataSource(cfg);
        createSchema();
    }

    private void createSchema() throws SQLException {
        blocking(c -> {
            exec(c, """
                    CREATE TABLE IF NOT EXISTS ef_players (
                        uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                        name VARCHAR(32),
                        lang VARCHAR(8),
                        tokens BIGINT NOT NULL DEFAULT 0,
                        ranking_points BIGINT NOT NULL DEFAULT 0
                    )""");
            exec(c, """
                    CREATE TABLE IF NOT EXISTS ef_event_instances (
                        id VARCHAR(64) NOT NULL PRIMARY KEY,
                        template VARCHAR(64) NOT NULL,
                        server_id VARCHAR(64) NOT NULL,
                        status VARCHAR(16) NOT NULL,
                        started_at BIGINT NOT NULL,
                        ended_at BIGINT
                    )""");
            exec(c, """
                    CREATE TABLE IF NOT EXISTS ef_event_scores (
                        instance_id VARCHAR(64) NOT NULL,
                        score_type VARCHAR(8) NOT NULL,
                        score_key VARCHAR(64) NOT NULL,
                        display_name VARCHAR(64),
                        points BIGINT NOT NULL DEFAULT 0,
                        PRIMARY KEY (instance_id, score_type, score_key)
                    )""");
            exec(c, """
                    CREATE TABLE IF NOT EXISTS ef_pending_rewards (
                        id VARCHAR(36) NOT NULL PRIMARY KEY,
                        player_uuid VARCHAR(36) NOT NULL,
                        reward_type VARCHAR(20) NOT NULL,
                        amount DOUBLE PRECISION NOT NULL DEFAULT 0,
                        command TEXT,
                        instance_id VARCHAR(64),
                        created_at BIGINT NOT NULL,
                        delivered_at BIGINT
                    )""");
            // Indeks – składnia różni się między dialektami, więc błąd "już istnieje" ignorujemy.
            try {
                exec(c, "CREATE INDEX ef_rewards_player ON ef_pending_rewards (player_uuid)");
            } catch (SQLException ignored) {
                // indeks już istnieje
            }
            return null;
        });
    }

    /** Wykonuje zapytanie w puli wątków bazy; wynik dostarcza przyszłość. */
    public <T> CompletableFuture<T> async(SqlFunction<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection c = dataSource.getConnection()) {
                return work.apply(c);
            } catch (SQLException ex) {
                throw new CompletionException(ex);
            }
        }, executor).whenComplete((result, ex) -> {
            if (ex != null) {
                plugin.getLogger().log(Level.SEVERE, "Błąd zapisu/odczytu bazy EventForge", ex);
            }
        });
    }

    /** Synchroniczne wykonanie – tylko przy wyłączaniu serwera lub w testach. */
    public <T> T blocking(SqlFunction<T> work) throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            return work.apply(c);
        }
    }

    // ---------------------------------------------------------------- pomocnicze SQL

    public static int update(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    public static <T> List<T> query(Connection c, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapper.map(rs));
                }
                return out;
            }
        }
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            if (params[i] == null) {
                ps.setNull(i + 1, Types.VARCHAR);
            } else {
                ps.setObject(i + 1, params[i]);
            }
        }
    }

    private static void exec(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement()) {
            st.execute(sql);
        }
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
