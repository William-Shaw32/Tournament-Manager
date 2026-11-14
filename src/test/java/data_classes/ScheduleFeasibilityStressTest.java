package data_classes;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.Test;

public class ScheduleFeasibilityStressTest
{
    @Test(timeout = 60000) public void largerRostersAcrossProgressAndRoundBoundaries()
    {
        int snapshots = 0, decisions = 0;
        for(int p : new int[] {6, 7, 8, 9, 10, 12, 16, 24})
        {
            var settings = new LinkedHashSet<Integer>(List.of(2, p - 2, p - 1, p,
                p + 1, 2 * (p - 1), 3 * (p - 1) + 2));
            for(int g : settings)
            {
                if(p * g % 2 != 0) continue;
                int total = p * g / 2, roundSize = p * (p - 1) / 2;
                var progress = new LinkedHashSet<Integer>(List.of(0, 1, total / 4,
                    total / 2, total - 2, total - 1, total));
                for(int boundary = roundSize; boundary < total; boundary += roundSize)
                    progress.addAll(List.of(boundary - 1, boundary, boundary + 1));
                for(int completed : progress)
                    for(boolean scattered : new boolean[] {false, true})
                        for(int added : new int[] {0, 1, 2})
                        {
                            var roster = TournamentProgressTest.roster(p + added);
                            Schedule schedule = TournamentProgressTest.fixture(roster, p, g, completed, scattered);
                            var check = new ScheduleFeasibility(roster, schedule);
                            int fullBound = schedule.getRoundRobinRounds().size() * (roster.size() - 1);
                            assertTrue("full-round completion", check.isFeasible(fullBound));
                            if(added == 0) assertTrue("original schedule is a witness", check.isFeasible(g));
                            var options = check.nearestOptions(g);
                            int higher = options.higher().orElseThrow();
                            assertTrue(higher > g);
                            assertTrue(check.isFeasible(higher));
                            for(int candidate = g + 1; candidate < higher; candidate++)
                            {
                                assertFalse(check.isFeasible(candidate));
                                decisions++;
                            }
                            if(options.lower().isPresent())
                            {
                                int lower = options.lower().orElseThrow();
                                assertTrue(lower > 0 && lower < g);
                                assertTrue(check.isFeasible(lower));
                                for(int candidate = lower + 1; candidate < g; candidate++)
                                {
                                    assertFalse(check.isFeasible(candidate));
                                    decisions++;
                                }
                            }
                            else
                                for(int candidate = 1; candidate < g; candidate++)
                                {
                                    assertFalse(check.isFeasible(candidate));
                                    decisions++;
                                }
                            assertEquals(check.isFeasible(g), options.current().isPresent());
                            snapshots++;
                        }
            }
        }
        System.out.println("Larger-roster stress: " + snapshots + " snapshots; "
            + decisions + " intervening candidate checks, plus feasibility/certificate checks per snapshot.");
    }

    @Test(timeout = 60000) public void realScheduleBuilderOutputAtEveryProgressStage()
    {
        int snapshots = 0;
        for(int p = 2; p <= 12; p++)
            for(int g : new LinkedHashSet<>(List.of(2, p - 1, p, 2 * (p - 1), 2 * (p - 1) + 2)))
            {
                if(p * g % 2 != 0) continue;
                var originals = TournamentProgressTest.roster(p);
                Schedule generated = new ScheduleBuilder(originals, g).build();
                var games = new ArrayList<Game>();
                for(Schedule.Round round : generated.getRoundRobinRounds()) games.addAll(round.getGames());
                int[] counts = new int[p];
                for(Game game : games)
                {
                    counts[originals.indexOf(game.getPlayerA())]++;
                    counts[originals.indexOf(game.getPlayerB())]++;
                }
                for(int count : counts) assertEquals(g, count);
                var expanded = new ArrayList<>(originals);
                expanded.add(new Player("Newcomer", null));
                boolean[] previous = null;
                for(int completed = 0; completed <= games.size(); completed++)
                {
                    if(completed > 0) games.get(completed - 1).markPlayed();
                    var check = new ScheduleFeasibility(expanded, generated);
                    int bound = generated.getRoundRobinRounds().size() * p;
                    boolean[] feasible = new boolean[bound + 1];
                    for(int candidate = 0; candidate <= bound; candidate++)
                    {
                        feasible[candidate] = check.isFeasible(candidate);
                        // Fixing another result can remove completions, but cannot create one.
                        if(previous != null && feasible[candidate]) assertTrue(previous[candidate]);
                    }
                    assertTrue(feasible[bound]);
                    assertTrue(new ScheduleFeasibility(originals, generated).isFeasible(g));
                    previous = feasible;
                    snapshots++;
                }
            }
        System.out.println("Existing ScheduleBuilder integration: " + snapshots
            + " snapshots, checking every played-game count and every candidate through full completion.");
    }

    @Test public void nearCompletionAndSpilloverExpectedResults()
    {
        // Eight original players, one full round plus a 1-game-each partial round.
        // After adding player nine, the final partial round needs two games each:
        // one each violates parity, and a new full round is not required.
        var roster = TournamentProgressTest.roster(9);
        for(int completed : new int[] {30, 31, 32})
        {
            var check = new ScheduleFeasibility(roster,
                TournamentProgressTest.fixture(roster, 8, 8, completed, false));
            assertFalse(check.isFeasible(8)); // Played games in round two cannot be dropped.
            assertFalse(check.isFeasible(9)); // Nine players times nine is odd.
            assertTrue(check.isFeasible(10)); // Full round of 8, partial round of 2.
            assertFalse(check.nearestOptions(8).lower().isPresent());
            assertEquals(10, check.nearestOptions(8).higher().orElseThrow());
        }
        // Last unplayed match can instead become two matches involving newcomer.
        Schedule almostDone = TournamentProgressTest.fixture(roster, 8, 2, 7, false);
        assertTrue(new ScheduleFeasibility(roster, almostDone).isFeasible(2));
        Schedule done = TournamentProgressTest.fixture(roster, 8, 2, 8, false);
        assertFalse(new ScheduleFeasibility(roster, done).isFeasible(2));
        assertEquals(4, new ScheduleFeasibility(roster, done).nearestOptions(2).higher().orElseThrow());
    }
}
