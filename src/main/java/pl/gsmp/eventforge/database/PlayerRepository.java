package pl.gsmp.eventforge.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Dane graczy: wybrany język, tokeny eventowe i punkty rankingowe (globalne). */
public final class PlayerRepository {

    private final Database db;

    public PlayerRepository(Database db) {
        this.db = db;
    }

    public CompletableFuture<Optional<String>> manualLanguage(UUID uuid) {
        return db.async(c -> Database.query(c, "SELECT lang FROM ef_players WHERE uuid = ?",
                        rs -> rs.getString(1), uuid.toString())
                .stream().filter(s -> s != null).findFirst());
    }

    public CompletableFuture<Void> saveLanguage(UUID uuid, String name, String lang) {
        return db.<Void>async(c -> {
            ensureRow(c, uuid.toString(), name);
            Database.update(c, "UPDATE ef_players SET lang = ? WHERE uuid = ?", lang, uuid.toString());
            return null;
        });
    }

    public CompletableFuture<Long> tokens(UUID uuid) {
        return db.async(c -> Database.query(c, "SELECT tokens FROM ef_players WHERE uuid = ?",
                        rs -> rs.getLong(1), uuid.toString())
                .stream().findFirst().orElse(0L));
    }

    public CompletableFuture<Void> addTokens(UUID uuid, String name, long amount) {
        return addColumn(uuid, name, "tokens", amount);
    }

    /** Pobiera tokeny tylko, gdy saldo wystarcza. Zwraca {@code true} przy sukcesie. */
    public CompletableFuture<Boolean> takeTokens(UUID uuid, long amount) {
        return db.async(c -> Database.update(c,
                "UPDATE ef_players SET tokens = tokens - ? WHERE uuid = ? AND tokens >= ?",
                amount, uuid.toString(), amount) > 0);
    }

    public CompletableFuture<Long> rankingPoints(UUID uuid) {
        return db.async(c -> Database.query(c, "SELECT ranking_points FROM ef_players WHERE uuid = ?",
                        rs -> rs.getLong(1), uuid.toString())
                .stream().findFirst().orElse(0L));
    }

    public CompletableFuture<Void> addRankingPoints(UUID uuid, String name, long amount) {
        return addColumn(uuid, name, "ranking_points", amount);
    }

    private CompletableFuture<Void> addColumn(UUID uuid, String name, String column, long amount) {
        return db.<Void>async(c -> {
            ensureRow(c, uuid.toString(), name);
            // Nazwa kolumny pochodzi wyłącznie z kodu (stałe), nie z danych wejściowych.
            Database.update(c, "UPDATE ef_players SET " + column + " = " + column + " + ? WHERE uuid = ?",
                    amount, uuid.toString());
            return null;
        });
    }

    /** Tworzy wiersz gracza, jeśli go nie ma, i uzupełnia nazwę (COALESCE nie nadpisuje pustą wartością). */
    static void ensureRow(Connection c, String uuid, String name) throws SQLException {
        int updated = Database.update(c, "UPDATE ef_players SET name = COALESCE(?, name) WHERE uuid = ?", name, uuid);
        if (updated == 0) {
            Database.update(c, "INSERT INTO ef_players (uuid, name) VALUES (?, ?)", uuid, name);
        }
    }
}
