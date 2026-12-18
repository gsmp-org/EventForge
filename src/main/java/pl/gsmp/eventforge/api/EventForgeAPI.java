package pl.gsmp.eventforge.api;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import pl.gsmp.eventforge.rewards.RewardType;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Publiczne API EventForge dla innych pluginów. Pobierz instancję:
 * <pre>{@code
 * EventForgeAPI.get().ifPresent(api -> api.giveTokens(uuid, name, 10));
 * }</pre>
 * Wszystkie metody zapisujące są asynchroniczne (baza danych) – nie blokują wątku gry.
 */
public interface EventForgeAPI {

    static Optional<EventForgeAPI> get() {
        var rsp = Bukkit.getServicesManager().getRegistration(EventForgeAPI.class);
        return rsp == null ? Optional.empty() : Optional.of(rsp.getProvider());
    }

    CompletableFuture<Long> getTokens(UUID player);

    CompletableFuture<Void> giveTokens(UUID player, String name, long amount);

    /** {@code true}, gdy saldo wystarczyło. */
    CompletableFuture<Boolean> takeTokens(UUID player, long amount);

    CompletableFuture<Long> getRankingPoints(UUID player);

    CompletableFuture<Void> addRankingPoints(UUID player, String name, long amount);

    /** Kolejkuje nagrodę – gracz odbierze ją przy wejściu na serwer lub przez /event rewards. */
    CompletableFuture<Void> queueReward(UUID player, RewardType type, double amount, String command);

    Optional<ActiveEventInfo> activeEvent();

    /** Dodaje punkty graczowi w aktywnym evencie (np. za czynność z innego pluginu). {@code false}, jeśli nie bierze udziału. */
    boolean addEventPoints(UUID player, long points);

    /** {@code true}, gdy lokalizacja leży w strefie eventu, którego reguła ignore-territory-borders jest włączona. */
    boolean isTerritoryIgnored(Location location);
}
