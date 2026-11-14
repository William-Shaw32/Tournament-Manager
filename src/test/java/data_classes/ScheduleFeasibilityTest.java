package data_classes;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class ScheduleFeasibilityTest
{
    private static ArrayList<Player> players(int n)
    {
        ArrayList<Player> result = new ArrayList<>();
        for(int i = 0; i < n; i++) result.add(new Player("P" + i, null));
        return result;
    }

    private static Game played(List<Player> players, int a, int b)
    {
        Game game = new Game(players.get(a), players.get(b));
        game.markPlayed();
        return game;
    }

    @Test public void emptyTournamentAndParity()
    {
        ScheduleFeasibility check = new ScheduleFeasibility(players(9), new Schedule());
        assertTrue(check.isFeasible(0));
        assertTrue(check.isFeasible(2));
        assertFalse(check.isFeasible(3));
        assertFalse(check.isFeasible(-1));
        var options = check.nearestOptions(2);
        assertFalse(options.lower().isPresent());
        assertEquals(2, options.current().orElseThrow());
        assertEquals(4, options.higher().orElseThrow());
    }

    @Test public void playedPairingsCreateGapBeyondParity()
    {
        var roster = players(6);
        var games = new ArrayList<Game>();
        for(int a = 0; a < 3; a++)
            for(int b = 3; b < 6; b++) games.add(played(roster, a, b));
        Schedule schedule = new Schedule(games, 15);
        ScheduleFeasibility check = new ScheduleFeasibility(roster, schedule);
        assertTrue(check.isFeasible(3));
        assertFalse(check.isFeasible(4));
        assertTrue(check.isFeasible(5));
        var options = check.nearestOptions(4);
        assertEquals(3, options.lower().orElseThrow());
        assertFalse(options.current().isPresent());
        assertEquals(5, options.higher().orElseThrow());
        var atThree = check.nearestOptions(3);
        assertFalse(atThree.lower().isPresent());
        assertTrue(atThree.current().isPresent());
        assertEquals(5, atThree.higher().orElseThrow());
        assertSame(games.getFirst(), schedule.getGame(0));
        assertEquals(9, schedule.getGamesInRound(0).size());
    }

    @Test public void multipleRoundsAndSpillover()
    {
        var roster = players(4); // Three original players plus newcomer.
        var games = new ArrayList<Game>();
        for(int round = 0; round < 2; round++)
            for(int a = 0; a < 3; a++)
                for(int b = a + 1; b < 3; b++) games.add(played(roster, a, b));
        ScheduleFeasibility check = new ScheduleFeasibility(roster, new Schedule(games, 3));
        assertFalse(check.isFeasible(3)); // Cannot discard played second round.
        assertFalse(check.isFeasible(4)); // Second round target 1, but old players played 2.
        assertFalse(check.isFeasible(5)); // Newcomer cannot catch up in partial round.
        assertTrue(check.isFeasible(6)); // Complete both rounds, repeat only across rounds.
        assertEquals(6, check.nearestOptions(4).higher().orElseThrow());
        assertFalse(check.nearestOptions(4).lower().isPresent());
    }

    @Test public void unplayedGamesAndUnstartedPlayoffsDoNotConstrainSnapshot()
    {
        var roster = players(4);
        var games = new ArrayList<Game>();
        games.add(new Game(roster.get(0), roster.get(1)));
        Schedule schedule = new Schedule(games, 6);
        schedule.setPlayoffs(4);
        ScheduleFeasibility check = new ScheduleFeasibility(roster, schedule);
        assertTrue(check.isFeasible(1));
        var options = check.nearestOptions(2);
        assertEquals(1, options.lower().orElseThrow());
        assertEquals(2, options.current().orElseThrow());
        assertEquals(3, options.higher().orElseThrow());
        games.getFirst().markPlayed(); // Snapshot remains independent of subsequent edits.
        assertTrue(check.isFeasible(0));
        schedule.startPlayoffs(roster);
        assertThrows(IllegalArgumentException.class, () -> new ScheduleFeasibility(roster, schedule));
    }

    @Test public void invalidHistoryAndRosterAreRejected()
    {
        var roster = players(4);
        var games = new ArrayList<Game>();
        games.add(played(roster, 0, 1));
        games.add(played(roster, 1, 0));
        assertThrows(IllegalArgumentException.class,
            () -> new ScheduleFeasibility(roster, new Schedule(games, 6)));
        assertThrows(IllegalArgumentException.class,
            () -> new ScheduleFeasibility(List.of(roster.get(0), roster.get(0)), new Schedule()));
        assertThrows(IllegalArgumentException.class,
            () -> new ScheduleFeasibility(players(4), new Schedule(games, 6)));
    }

    private static boolean[][] graph(int n, int mask)
    {
        boolean[][] result = new boolean[n][n];
        int bit = 0;
        for(int a = 0; a < n; a++)
            for(int b = a + 1; b < n; b++, bit++)
                if((mask & (1 << bit)) != 0) result[a][b] = result[b][a] = true;
        return result;
    }

    private static int regularDegree(boolean[][] graph)
    {
        int degree = -1;
        for(boolean[] row : graph)
        {
            int count = 0;
            for(boolean edge : row) if(edge) count++;
            if(degree != -1 && degree != count) return -1;
            degree = count;
        }
        return degree;
    }

    @Test public void completionMatchesIndependentEnumeration()
    {
        // Oracle enumerates ALL final simple graphs, not the production matching reduction.
        for(int n = 2; n <= 6; n++)
        {
            int possibilities = 1 << (n * (n - 1) / 2);
            List<List<Integer>> regular = new ArrayList<>();
            for(int target = 0; target < n; target++) regular.add(new ArrayList<>());
            for(int mask = 0; mask < possibilities; mask++)
            {
                int degree = regularDegree(graph(n, mask));
                if(degree >= 0) regular.get(degree).add(mask);
            }
            for(int history = 0; history < possibilities; history++)
            {
                for(int target = 0; target < n; target++)
                {
                    boolean expected = false;
                    for(int finalGraph : regular.get(target))
                        if((finalGraph & history) == history) { expected = true; break; }
                    assertEquals("n=" + n + " history=" + history + " target=" + target,
                        expected, RoundCompletion.isFeasible(graph(n, history), target));
                }
            }
        }
    }

    @Test public void blossomMatchesLargerSeededGraphs()
    {
        Random random = new Random(8217);
        for(int n : new int[] {8, 10, 12})
            for(int sample = 0; sample < 1000; sample++)
            {
                boolean[][] matrix = new boolean[n][n];
                var edges = PerfectMatching.graph(n);
                double density = random.nextDouble();
                for(int a = 0; a < n; a++)
                    for(int b = a + 1; b < n; b++)
                        if(random.nextDouble() < density)
                        {
                            matrix[a][b] = matrix[b][a] = true;
                            PerfectMatching.connect(edges, a, b);
                        }
                assertEquals(bruteMatching(matrix, (1 << n) - 1), new PerfectMatching(edges).exists());
            }
    }

    private static boolean bruteMatching(boolean[][] graph, int unmatched)
    {
        if(unmatched == 0) return true;
        int first = Integer.numberOfTrailingZeros(unmatched);
        int others = unmatched & ~(1 << first);
        for(int b = first + 1; b < graph.length; b++)
            if((others & (1 << b)) != 0 && graph[first][b]
                && bruteMatching(graph, others & ~(1 << b))) return true;
        return false;
    }

    @Test public void blossomMatchesIndependentOracleForEverySixVertexGraph()
    {
        for(int mask = 0; mask < (1 << 15); mask++)
        {
            boolean[][] matrix = graph(6, mask);
            var edges = PerfectMatching.graph(6);
            for(int a = 0; a < 6; a++)
                for(int b = a + 1; b < 6; b++)
                    if(matrix[a][b]) PerfectMatching.connect(edges, a, b);
            assertEquals("graph=" + mask, bruteMatching(matrix, 63), new PerfectMatching(edges).exists());
        }
    }

    @Test public void optionsMatchBoundedEnumerationAndIntegerLimits()
    {
        var roster = players(6);
        var games = new ArrayList<Game>();
        games.add(played(roster, 0, 1));
        ScheduleFeasibility check = new ScheduleFeasibility(roster, new Schedule(games, 15));
        for(int current = 0; current <= 20; current++)
        {
            var options = check.nearestOptions(current);
            int lower = -1, higher = -1;
            for(int candidate = 1; candidate < current; candidate++)
                if(check.isFeasible(candidate)) lower = candidate;
            for(int candidate = current + 1; candidate <= 30; candidate++)
                if(check.isFeasible(candidate)) { higher = candidate; break; }
            assertEquals(lower, options.lower().orElse(-1));
            assertEquals(higher, options.higher().orElse(-1));
        }
        assertFalse(check.nearestOptions(Integer.MAX_VALUE).higher().isPresent());
    }
}
