package pl.gsmp.eventforge.economy;

import pl.gsmp.eventforge.database.PlayerRepository;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Manager tokenów eventowych. Wszystkie operacje są asynchroniczne (baza),
 * a saldo zmienia się atomowo po stronie SQL, więc równoległe wypłaty nie gubią wartości.
 */
public final class TokenService {

    private final PlayerRepository players;

    public TokenService(PlayerRepository players) {
        this.players = players;
    }

    public CompletableFuture<Long> balance(UUID player) {
        return players.tokens(player);
    }

    public CompletableFuture<Void> give(UUID player, String name, long amount) {
        if (amount <= 0) {
            return CompletableFuture.completedFuture(null);
        }
        return players.addTokens(player, name, amount);
    }

    /** {@code true} gdy saldo wystarczyło i tokeny zostały pobrane. */
    public CompletableFuture<Boolean> take(UUID player, long amount) {
        if (amount <= 0) {
            return CompletableFuture.completedFuture(true);
        }
        return players.takeTokens(player, amount);
    }
}
