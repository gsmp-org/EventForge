package pl.gsmp.eventforge.scoring;

import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Team;

import java.util.Optional;

/**
 * Hook grupowania (kraje / gildie). Domyślnie kraj = drużyna z Scoreboard, w której jest gracz.
 * Inne pluginy mogą podać własną implementację przez EventForgeAPI (zob. README).
 */
@FunctionalInterface
public interface CountryProvider {

    Optional<String> groupOf(Player player);

    static CountryProvider none() {
        return player -> Optional.empty();
    }

    static CountryProvider scoreboardTeams() {
        return player -> {
            Team team = player.getScoreboard().getEntryTeam(player.getName());
            return team == null ? Optional.empty() : Optional.of(team.getName());
        };
    }
}
