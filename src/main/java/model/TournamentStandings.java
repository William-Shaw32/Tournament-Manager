package model;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Recalculates only this tournament's counted results, retaining any earlier statistics. */
public final class TournamentStandings
{
    private TournamentStandings() {}

    /**
     * Adds up everyone's statistics from the round robin games that count, without changing the players
     * @param baseline Statistics kept from before this tournament, which the results are added to
     */
    public static Map<Player, Player.Statistics> calculate(List<Player> roster, Schedule schedule,
        Map<Player, Player.Statistics> baseline)
    {
        Map<Player, Player> accumulators = new IdentityHashMap<>();
        for(Player player : roster)
        {
            Player accumulator = new Player(player.getName(), player.getColour());
            Player.Statistics initial = baseline.get(player);
            if(initial != null) accumulator.restoreStatistics(initial);
            accumulators.put(player, accumulator);
        }
        for(Schedule.Round round : schedule.getRoundRobinRounds())
            for(Game game : round.getGames())
            {
                if(!game.countsForStandings()) continue;
                if(game.getScoreA() == null || game.getScoreB() == null)
                    throw new IllegalStateException("Completed game is missing its scores");
                Player a = accumulators.get(game.getPlayerA()), b = accumulators.get(game.getPlayerB());
                if(a == null || b == null) throw new IllegalArgumentException("Counted game references an inactive player");
                a.updateStats(game.getScoreA(), game.getScoreB());
                b.updateStats(game.getScoreB(), game.getScoreA());
            }
        Map<Player, Player.Statistics> result = new IdentityHashMap<>();
        for(Player player : roster) result.put(player, accumulators.get(player).statistics());
        return result;
    }
}
