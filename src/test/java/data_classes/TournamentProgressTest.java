package data_classes;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

/** Every parameter is reported separately by JUnit, including its exact progress. */
@RunWith(Parameterized.class)
public class TournamentProgressTest
{
    private static final Map<Integer, boolean[][]> ORACLES = new HashMap<>();
    private final int originalPlayers, gamesEach, playedCount, addedPlayers;

    public TournamentProgressTest(int originalPlayers, int gamesEach, int playedCount, int addedPlayers)
    {
        this.originalPlayers = originalPlayers;
        this.gamesEach = gamesEach;
        this.playedCount = playedCount;
        this.addedPlayers = addedPlayers;
    }

    @Parameterized.Parameters(name = "p={0},g={1},played={2},new={3}")
    public static List<Object[]> cases()
    {
        List<Object[]> result = new ArrayList<>();
        for(int p = 2; p <= 5; p++)
            for(int g = 1; g <= 3 * (p - 1) + 2; g++)
            {
                if(p * g % 2 != 0) continue;
                for(int played = 0; played <= p * g / 2; played++)
                    for(int added = 0; added <= Math.min(2, 6 - p); added++)
                        result.add(new Object[] {p, g, played, added});
            }
        return result;
    }

    static ArrayList<Player> roster(int n)
    {
        var result = new ArrayList<Player>();
        for(int i = 0; i < n; i++) result.add(new Player("Player " + i, null));
        return result;
    }

    /** Seeded round-robin fixture independent of ScheduleBuilder and matching. */
    static Schedule fixture(List<Player> roster, int originalPlayers, int g, int played, boolean scattered)
    {
        var games = new ArrayList<Game>();
        int full = g / (originalPlayers - 1), remainder = g % (originalPlayers - 1);
        Random random = new Random(973L * originalPlayers + g);
        for(int round = 0; round < full + (remainder > 0 ? 1 : 0); round++)
        {
            var pairs = new ArrayList<int[]>();
            int target = round < full ? originalPlayers - 1 : remainder;
            for(int a = 0; a < originalPlayers; a++)
                for(int b = a + 1; b < originalPlayers; b++)
                {
                    int distance = Math.min(b - a, originalPlayers - (b - a));
                    if(target == originalPlayers - 1 || distance <= target / 2
                        || (target % 2 == 1 && b - a == originalPlayers / 2))
                        pairs.add(new int[] {a, b});
                }
            Collections.shuffle(pairs, random);
            for(int[] pair : pairs) games.add(new Game(roster.get(pair[0]), roster.get(pair[1])));
        }
        assertEquals(originalPlayers * g / 2, games.size());
        var markingOrder = new ArrayList<>(games);
        if(scattered) Collections.shuffle(markingOrder, random);
        for(int i = 0; i < played; i++) markingOrder.get(i).markPlayed();
        return new Schedule(games, originalPlayers * (originalPlayers - 1) / 2);
    }

    /** Table built by enumerating final regular graphs and all their subgraphs. */
    private static boolean[][] oracle(int n)
    {
        return ORACLES.computeIfAbsent(n, count ->
        {
            int possibilities = 1 << (count * (count - 1) / 2);
            boolean[][] possible = new boolean[count][possibilities];
            for(int mask = 0; mask < possibilities; mask++)
            {
                int[] degrees = new int[count];
                int bit = 0;
                for(int a = 0; a < count; a++)
                    for(int b = a + 1; b < count; b++, bit++)
                        if((mask & (1 << bit)) != 0) { degrees[a]++; degrees[b]++; }
                boolean regular = true;
                for(int degree : degrees) regular &= degree == degrees[0];
                if(!regular) continue;
                int subgraph = mask;
                while(true)
                {
                    possible[degrees[0]][subgraph] = true;
                    if(subgraph == 0) break;
                    subgraph = (subgraph - 1) & mask;
                }
            }
            return possible;
        });
    }

    private static boolean expected(List<Player> roster, Schedule schedule, int target)
    {
        int n = roster.size();
        // Verify each round independently, including rounds absent from the candidate.
        int roundIndex = 0;
        for(Schedule.Round round : schedule.getRoundRobinRounds())
        {
            int roundTarget = Math.max(0, Math.min(n - 1, target - roundIndex * (n - 1)));
            int mask = 0;
            for(Game game : round.getGames())
            {
                if(!game.getPlayed()) continue;
                int a = roster.indexOf(game.getPlayerA()), b = roster.indexOf(game.getPlayerB());
                if(a > b) { int temp = a; a = b; b = temp; }
                int bit = a * (2 * n - a - 1) / 2 + b - a - 1;
                mask |= 1 << bit;
            }
            if(!oracle(n)[roundTarget][mask]) return false;
            roundIndex++;
        }
        // Newly introduced rounds have no history but still must satisfy parity.
        return oracle(n)[target % (n - 1)][0];
    }

    @Test public void everyCandidateAndNearestOptionMatchesExhaustiveOracle()
    {
        for(boolean scattered : new boolean[] {false, true})
        {
            var players = roster(originalPlayers + addedPlayers);
            Schedule schedule = fixture(players, originalPlayers, gamesEach, playedCount, scattered);
            ScheduleFeasibility check = new ScheduleFeasibility(players, schedule);
            int rounds = (gamesEach + originalPlayers - 2) / (originalPlayers - 1);
            int limit = Math.max(gamesEach + players.size(), (rounds + 1) * (players.size() - 1));
            boolean[] feasible = new boolean[limit + 1];
            for(int candidate = 0; candidate <= limit; candidate++)
            {
                feasible[candidate] = expected(players, schedule, candidate);
                assertEquals("candidate=" + candidate + ",scattered=" + scattered,
                    feasible[candidate], check.isFeasible(candidate));
            }
            // Check several current values, including the original setting and a boundary.
            for(int current : new int[] {gamesEach, players.size() - 1, rounds * (players.size() - 1)})
            {
                var options = check.nearestOptions(current);
                int lower = -1, higher = -1;
                for(int candidate = 1; candidate < current; candidate++)
                    if(feasible[candidate]) lower = candidate;
                for(int candidate = current + 1; candidate <= limit; candidate++)
                    if(feasible[candidate]) { higher = candidate; break; }
                assertEquals(lower, options.lower().orElse(-1));
                assertEquals(current > 0 && feasible[current] ? current : -1, options.current().orElse(-1));
                assertEquals(higher, options.higher().orElse(-1));
            }
            int stillPlayed = 0;
            for(Schedule.Round round : schedule.getRoundRobinRounds())
                for(Game game : round.getGames()) if(game.getPlayed()) stillPlayed++;
            assertEquals(playedCount, stillPlayed);
            for(Player player : players) assertEquals(0, player.getGamesPlayed());
        }
    }
}
