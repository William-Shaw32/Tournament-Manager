package data_classes;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Read-only snapshot for rebuilding unplayed preliminary games after roster changes.
 * Played games retain their round index; unplayed games impose no constraints.
 * Each full round gives everyone N-1 games, followed by at most one regular
 * partial round. This checks existence only; it does not mutate or order games.
 * Reopening earlier rounds to add their missing games is allowed by this model.
 */
public final class ScheduleFeasibility
{
    private final int playerCount;
    private final List<boolean[][]> playedRounds = new ArrayList<>();

    /** The roster must include all existing players and any newcomers. */
    public ScheduleFeasibility(List<Player> players, Schedule schedule)
    {
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(schedule, "schedule");
        if(players.size() < 2) throw new IllegalArgumentException("At least two players are required");
        if(schedule.playoffsStarted())
            throw new IllegalArgumentException("Cannot rebuild preliminary games after playoffs start");
        playerCount = players.size();
        IdentityHashMap<Player, Integer> indices = new IdentityHashMap<>();
        for(int i = 0; i < players.size(); i++)
        {
            Player player = Objects.requireNonNull(players.get(i), "player");
            if(indices.put(player, i) != null)
                throw new IllegalArgumentException("Roster contains the same player twice");
        }
        for(Schedule.Round round : schedule.getRoundRobinRounds())
        {
            boolean[][] played = new boolean[playerCount][playerCount];
            for(Game game : round.getGames())
            {
                if(game.isDiscounted()) continue;
                if(game.isPlayoff()) throw new IllegalArgumentException("Playoff game in preliminary round");
                Integer a = indices.get(game.getPlayerA()), b = indices.get(game.getPlayerB());
                if(a == null || b == null || a.equals(b))
                    throw new IllegalArgumentException("Game must reference two distinct roster players");
                if(!game.getPlayed()) continue;
                if(played[a][b]) throw new IllegalArgumentException("Repeated played pairing within a round");
                played[a][b] = played[b][a] = true;
            }
            playedRounds.add(played);
        }
        // Trailing unplayed rounds may disappear, but internal round indices stay fixed.
        while(!playedRounds.isEmpty() && isEmpty(playedRounds.getLast()))
            playedRounds.removeLast();
    }

    private static boolean isEmpty(boolean[][] played)
    {
        for(boolean[] row : played)
            for(boolean value : row) if(value) return false;
        return true;
    }

    /** Zero is feasible only if no preliminary games have been played. */
    public boolean isFeasible(int gamesEach)
    {
        if(gamesEach < 0 || (long)playerCount * gamesEach % 2 != 0) return false;
        int full = gamesEach / (playerCount - 1);
        int remainder = gamesEach % (playerCount - 1);
        long rounds = (long)full + (remainder == 0 ? 0 : 1);
        if(playedRounds.size() > rounds) return false;
        // Fixed pairings in full rounds always extend to the complete graph.
        if(remainder == 0 || full >= playedRounds.size()) return true;
        return RoundCompletion.isFeasible(playedRounds.get(full), remainder);
    }

    /** At most three choices; zero is intentionally excluded from playable options. */
    public record Options(OptionalInt lower, OptionalInt current, OptionalInt higher) {}

    /**
     * Searches bounded intervals, never an unbounded scheduling retry loop.
     * Completing all played rounds to full round robins supplies an upper bound.
     * A missing higher value means Java's integer range has been exhausted.
     */
    public Options nearestOptions(int currentGamesEach)
    {
        if(currentGamesEach < 0) throw new IllegalArgumentException("Negative games each");
        OptionalInt current = currentGamesEach > 0 && isFeasible(currentGamesEach)
            ? OptionalInt.of(currentGamesEach) : OptionalInt.empty();
        OptionalInt lower = OptionalInt.empty();
        long minimum = playedRounds.isEmpty() ? 1L
            : (long)(playedRounds.size() - 1) * (playerCount - 1) + 1;
        for(long candidate = (long)currentGamesEach - 1; candidate >= minimum; candidate--)
            if(isFeasible((int)candidate))
            {
                lower = OptionalInt.of((int)candidate);
                break;
            }
        long width = playerCount - 1L;
        long firstHigher = (long)currentGamesEach + 1;
        long bound = Math.max((long)playedRounds.size() * width,
            ((firstHigher + width - 1) / width) * width);
        OptionalInt higher = OptionalInt.empty();
        for(long candidate = Math.max(firstHigher, minimum); candidate <= Math.min(bound, Integer.MAX_VALUE); candidate++)
            if(isFeasible((int)candidate))
            {
                higher = OptionalInt.of((int)candidate);
                break;
            }
        return new Options(lower, current, higher);
    }
}
