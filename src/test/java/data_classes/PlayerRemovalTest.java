package data_classes;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class PlayerRemovalTest
{
    private static Map<Player, Player.Statistics> baseline(List<Player> roster)
    {
        Map<Player, Player.Statistics> result = new IdentityHashMap<>();
        for(Player player : roster) result.put(player, player.statistics());
        return result;
    }

    private static List<Game> all(Schedule schedule)
    {
        List<Game> result = new ArrayList<>();
        for(Schedule.Round round : schedule.getRoundRobinRounds()) result.addAll(round.getGames());
        return result;
    }

    private static void validate(List<Player> roster, Schedule schedule, int target)
    {
        int[] appearances = new int[roster.size()];
        for(Schedule.Round round : schedule.getRoundRobinRounds())
        {
            var pairs = new HashSet<String>();
            for(Game game : round.getGames())
            {
                if(game.isDiscounted())
                {
                    assertTrue(game.getPlayed());
                    assertFalse(game.canReorder());
                    assertNotNull(game.getScoreA());
                    continue;
                }
                int a = roster.indexOf(game.getPlayerA()), b = roster.indexOf(game.getPlayerB());
                assertTrue(a >= 0 && b >= 0 && a != b);
                assertTrue(pairs.add(Math.min(a,b) + ":" + Math.max(a,b)));
                appearances[a]++; appearances[b]++;
            }
        }
        for(int count : appearances) assertEquals(target, count);
        assertEquals((long)roster.size() * target / 2 - schedule.getCountedGamesPlayed(),
            schedule.getNumGamesRemaining());
    }

    @Test public void removalsAcrossProgressAndRoundBoundaries()
    {
        int rebuiltCount = 0;
        for(int p = 3; p <= 8; p++)
            for(int g = 1; g <= 3 * (p - 1) + 2; g++)
            {
                if(p * g % 2 != 0) continue;
                var originalRoster = TournamentProgressTest.roster(p);
                Schedule generated = new ScheduleBuilder(originalRoster, g).build();
                var originalGames = all(generated);
                var checkpoints = new HashSet<>(List.of(0, 1, originalGames.size()/2,
                    originalGames.size()-1, originalGames.size()));
                int roundSize = p * (p - 1) / 2;
                for(int point = roundSize; point < originalGames.size(); point += roundSize)
                    checkpoints.addAll(List.of(point-1, point, point+1));
                for(int progress : checkpoints)
                {
                    // Independent scored copy for every preview/progress scenario.
                    var games = new ArrayList<Game>();
                    for(int i = 0; i < originalGames.size(); i++)
                    {
                        Game source = originalGames.get(i);
                        Game game = new Game(source.getPlayerA(), source.getPlayerB());
                        if(i < progress) game.finish(11, i % 10);
                        games.add(game);
                    }
                    Schedule history = new Schedule(games, roundSize);
                    var baseline = baseline(originalRoster);
                    for(Player departing : originalRoster)
                    {
                        var survivors = new ArrayList<>(originalRoster);
                        survivors.remove(departing);
                        Schedule preview = history.withoutPlayer(departing);
                        for(Game original : games) assertFalse(original.isDiscounted());
                        var options = new ScheduleFeasibility(survivors, preview).nearestOptions(g);
                        assertTrue(options.higher().isPresent());
                        for(var option : List.of(options.lower(), options.current(), options.higher()))
                        {
                            if(option.isEmpty()) continue;
                            Schedule rebuilt = ScheduleRebuilder.rebuild(survivors, preview, option.getAsInt());
                            validate(survivors, rebuilt, option.getAsInt());
                            var stats = TournamentStandings.calculate(survivors, rebuilt, baseline);
                            for(Player survivor : survivors)
                            {
                                int expectedGames = 0, expectedWins = 0, won = 0, lost = 0;
                                for(Game game : games)
                                {
                                    if(!game.getPlayed() || game.getPlayerA() == departing || game.getPlayerB() == departing) continue;
                                    if(game.getPlayerA() == survivor || game.getPlayerB() == survivor)
                                    {
                                        expectedGames++;
                                        if(game.getWinner() == survivor) expectedWins++;
                                        boolean a = game.getPlayerA() == survivor;
                                        won += a ? game.getScoreA() : game.getScoreB();
                                        lost += a ? game.getScoreB() : game.getScoreA();
                                    }
                                }
                                assertEquals(expectedGames, stats.get(survivor).gamesPlayed());
                                assertEquals(expectedWins, stats.get(survivor).wins());
                                assertEquals(won, stats.get(survivor).ralliesWon());
                                assertEquals(lost, stats.get(survivor).ralliesLost());
                            }
                            rebuiltCount++;
                        }
                    }
                }
            }
        System.out.println("Withdrawal: " + rebuiltCount + " regenerated schedules and standings validated.");
    }

    @Test public void repeatedRemovalsAndAdditionsPreserveAllDiscountedHistory()
    {
        var roster = TournamentProgressTest.roster(7);
        var baseline = baseline(roster);
        Schedule current = new ScheduleBuilder(roster, 8).build();
        for(int i = 0; i < 12; i++) current.getGame(i).finish(11, 5);
        var oldResults = all(current).stream().filter(Game::getPlayed).toList();
        for(int removal = 0; removal < 5; removal++)
        {
            Player departing = roster.removeLast();
            Schedule preview = current.withoutPlayer(departing);
            int target = new ScheduleFeasibility(roster, preview).nearestOptions(8).higher().orElseThrow();
            current = ScheduleRebuilder.rebuild(roster, preview, target);
            validate(roster, current, target);
            TournamentStandings.calculate(roster, current, baseline);
            assertEquals(12, all(current).stream().filter(Game::getPlayed).count());
        }
        for(int i = 0; i < 3; i++)
        {
            roster.add(new Player("Guest " + i, null));
            int target = new ScheduleFeasibility(roster, current).nearestOptions(8).higher().orElseThrow();
            current = ScheduleRebuilder.rebuild(roster, current, target);
            validate(roster, current, target);
            TournamentStandings.calculate(roster, current, baseline);
            assertEquals(oldResults.size(), all(current).stream().filter(Game::getPlayed).count());
        }
    }

    @Test public void pastStatisticsSurviveDiscountingAndRecalculationIsIdempotent()
    {
        var roster = TournamentProgressTest.roster(3);
        Player a = roster.get(0), b = roster.get(1), c = roster.get(2);
        a.updateStats(21, 15);
        var baseline = baseline(roster);
        var games = new ArrayList<Game>();
        Game ab = new Game(a, b);
        ab.finish(ab.getPlayerA() == a ? 11 : 2, ab.getPlayerB() == a ? 11 : 2);
        Game ac = new Game(a, c);
        ac.finish(ac.getPlayerA() == a ? 11 : 4, ac.getPlayerB() == a ? 11 : 4);
        games.add(ab); games.add(ac);
        Schedule old = new Schedule(games, 3);
        Schedule preview = old.withoutPlayer(c);
        var survivors = List.of(a, b);
        var computed = TournamentStandings.calculate(survivors, preview, baseline);
        assertEquals(2, computed.get(a).wins());
        assertEquals(2, computed.get(a).gamesPlayed());
        assertEquals(32, computed.get(a).ralliesWon());
        assertEquals(17, computed.get(a).ralliesLost());
        a.restoreStatistics(computed.get(a));
        var repeated = TournamentStandings.calculate(survivors, preview, baseline);
        for(Player player : survivors) assertEquals(computed.get(player), repeated.get(player));
        assertFalse(ac.isDiscounted());
        assertEquals(1, preview.getCountedGamesPlayed());
    }

    @Test public void historyOnlyTrailingRoundsDoNotPreventShorterSchedules()
    {
        var roster = TournamentProgressTest.roster(3);
        var games = new ArrayList<Game>();
        for(int round = 0; round < 2; round++)
        {
            games.add(new Game(roster.get(0), roster.get(1)));
            games.add(new Game(roster.get(0), roster.get(2)));
            games.add(new Game(roster.get(1), roster.get(2)));
        }
        games.get(4).finish(11, 3);
        Schedule preview = new Schedule(games, 3).withoutPlayer(roster.get(2));
        var survivors = roster.subList(0, 2);
        assertTrue(new ScheduleFeasibility(survivors, preview).isFeasible(1));
        Schedule rebuilt = ScheduleRebuilder.rebuild(survivors, preview, 1);
        assertEquals(2, rebuilt.getRoundRobinRounds().size());
        assertTrue(rebuilt.getGamesInRound(1).getFirst().isDiscounted());
        validate(survivors, rebuilt, 1);
    }
}
