package data_classes;

import static org.junit.Assert.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class ScheduleRebuilderTest
{
    @Test public void seededRegenerationVariesTiedOrderAndPartialRoundOpponents()
    {
        var roster = TournamentProgressTest.roster(8);
        var firstGames = new HashSet<String>();
        var partialPairings = new HashSet<String>();
        for(int seed = 0; seed < 40; seed++)
        {
            for(int target : new int[] {1, 3, 7, 9})
            {
                Schedule original = new Schedule();
                Schedule rebuilt = ScheduleRebuilder.rebuild(roster, original, target, new Random(seed));
                validate(roster, original, rebuilt, target);
                Game first = rebuilt.getGame(0);
                firstGames.add(pair(roster, first));
                if(target == 1)
                {
                    var pairs = new java.util.TreeSet<String>();
                    for(Game game : rebuilt.getGamesInRound(0)) pairs.add(pair(roster, game));
                    partialPairings.add(pairs.toString());
                }
                Schedule again = ScheduleRebuilder.rebuild(roster, original, target, new Random(seed));
                for(int index = 0; rebuilt.getGame(index) != null; index++)
                    assertEquals(pair(roster, rebuilt.getGame(index)), pair(roster, again.getGame(index)));
            }
        }
        assertTrue("Tied opening games should vary", firstGames.size() > 1);
        assertTrue("Partial rounds should vary opponents, not just order", partialPairings.size() > 1);
    }

    private static String pair(List<Player> roster, Game game)
    {
        int a = roster.indexOf(game.getPlayerA()), b = roster.indexOf(game.getPlayerB());
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    @Test public void generatedSchedulesMatchAllOfferedOptionsAcrossProgress()
    {
        int builds = 0;
        for(int original = 2; original <= 10; original++)
            for(int gamesEach = 1; gamesEach <= 2 * (original - 1) + 2; gamesEach++)
            {
                if(original * gamesEach % 2 != 0) continue;
                int total = original * gamesEach / 2;
                for(int completed : new HashSet<>(List.of(0, 1, total / 2, total - 1, total)))
                    for(boolean scattered : new boolean[] {false, true})
                    {
                        var roster = TournamentProgressTest.roster(original + 1);
                        Schedule previous = TournamentProgressTest.fixture(roster, original, gamesEach, completed, scattered);
                        int spots = Math.min(original, 4);
                        previous.setPlayoffs(spots, Schedule.offersThirdPlaceGame(spots, original));
                        var options = new ScheduleFeasibility(roster, previous).nearestOptions(gamesEach);
                        for(var choice : List.of(options.lower(), options.current(), options.higher()))
                            if(choice.isPresent())
                            {
                                Schedule rebuilt = ScheduleRebuilder.rebuild(roster, previous, choice.getAsInt());
                                validate(roster, previous, rebuilt, choice.getAsInt());
                                builds++;
                            }
                    }
            }
        System.out.println("Schedule rebuilding: " + builds + " complete schedules validated.");
    }

    private static void validate(List<Player> roster, Schedule previous, Schedule rebuilt, int target)
    {
        int[] appearances = new int[roster.size()];
        int games = 0;
        var before = previous.getRoundRobinRounds();
        var after = rebuilt.getRoundRobinRounds();
        for(int r = 0; r < after.size(); r++)
        {
            var pairs = new HashSet<String>();
            for(Game game : after.get(r).getGames())
            {
                int a = roster.indexOf(game.getPlayerA()), b = roster.indexOf(game.getPlayerB());
                assertTrue(a >= 0 && b >= 0 && a != b);
                assertTrue("No repeat within a round", pairs.add(Math.min(a, b) + ":" + Math.max(a, b)));
                appearances[a]++; appearances[b]++;
                games++;
                if(game.getPlayed()) assertTrue(before.get(r).getGames().contains(game));
            }
        }
        for(int r = 0; r < before.size(); r++)
            for(Game game : before.get(r).getGames())
                if(game.getPlayed()) assertTrue("Retain played object and round", after.get(r).getGames().contains(game));
        for(int count : appearances) assertEquals(target, count);
        assertEquals((long)roster.size() * target / 2, games);
        assertEquals(previous.getPlayoffPlayerCount(), rebuilt.getPlayoffPlayerCount());
        assertEquals(previous.getThirdPlaceGame() != null, rebuilt.getThirdPlaceGame() != null);
        assertFalse(rebuilt.playoffsStarted());
    }

    @Test public void repeatedAdditionsAndResultsArePreserved()
    {
        var roster = TournamentProgressTest.roster(4);
        Schedule previous = new ScheduleBuilder(roster, 2).build();
        Game result = previous.getGame(0);
        result.finish(result.getPlayerA());
        result.getPlayerA().updateStats(11, 3);
        result.getPlayerB().updateStats(3, 11);
        for(int added = 0; added < 4; added++)
        {
            roster.add(new Player("Guest " + added, null));
            int chosen = new ScheduleFeasibility(roster, previous).nearestOptions(2).higher().orElseThrow();
            Schedule rebuilt = ScheduleRebuilder.rebuild(roster, previous, chosen);
            validate(roster, previous, rebuilt, chosen);
            assertSame(result, rebuilt.getRoundRobinRounds().getFirst().getGames().getFirst());
            assertSame(result.getPlayerA(), result.getWinner());
            assertEquals(1, result.getPlayerA().getWins());
            assertEquals(1, result.getPlayerA().getGamesPlayed());
            previous = rebuilt;
        }
    }

    @Test public void impossibleRequestsDoNotChangeOriginalSchedule()
    {
        var roster = TournamentProgressTest.roster(5);
        Schedule original = TournamentProgressTest.fixture(roster, 4, 2, 4, false);
        var first = original.getGame(0);
        assertThrows(IllegalArgumentException.class, () -> ScheduleRebuilder.rebuild(roster, original, 2));
        assertSame(first, original.getGame(0));
        assertEquals(4, original.getGamesInRound(0).size());
    }

    @Test public void advancementSkipsScatteredCompletedGamesAndFindsEnd()
    {
        var roster = TournamentProgressTest.roster(4);
        Schedule schedule = new ScheduleBuilder(roster, 3).build();
        schedule.getGame(0).markPlayed();
        schedule.getGame(2).markPlayed();
        schedule.getGame(3).markPlayed();
        assertEquals(1, schedule.nextUnplayedIndex(0));
        assertEquals(4, schedule.nextUnplayedIndex(2));
        schedule.getGame(4).markPlayed();
        schedule.getGame(5).markPlayed();
        assertEquals(6, schedule.nextUnplayedIndex(2));
    }
}
