package model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Plays tournaments through every stage without a screen. */
public class TournamentTest
{
    private static Tournament setup(int players)
    {
        Tournament tournament = new Tournament();
        for(int i = 1; i <= players; i++) tournament.addPlayer(new Player("Player " + i, Color.RED));
        return tournament;
    }

    private static Tournament started(int players, int gamesEach, int spots, boolean thirdPlaceGame)
    {
        Tournament tournament = setup(players);
        tournament.generateSchedule(gamesEach, spots, thirdPlaceGame);
        tournament.start();
        return tournament;
    }

    /** Finishes the current game and moves on, ordering an upcoming playoff round as the screen does. */
    private static void play(Tournament tournament, int first, int second)
    {
        tournament.recordResult(first, second);
        int upcoming = tournament.getPlayoffRoundToOrder();
        if(upcoming >= 0) tournament.orderPlayoffRound(upcoming);
        tournament.advance();
    }

    private static void playRoundRobin(Tournament tournament, Random random)
    {
        while(tournament.getCurrentGame() != null && !tournament.getCurrentGame().isPlayoff())
            play(tournament, random.nextBoolean() ? 11 : 4, 7);
    }

    /** Confirms an edit made with the schedule settings. */
    private static void edit(Tournament tournament, Schedule schedule, int spots, boolean thirdPlaceGame)
    {
        PlayoffLineup lineup = tournament.previewLineup();
        lineup.setSpots(spots);
        lineup.setThirdPlaceGame(thirdPlaceGame);
        tournament.applyEdit(schedule, lineup);
    }

    private static List<Integer> placements(Tournament tournament)
    {
        return tournament.getPlayers().stream().map(Player::getPlacement).toList();
    }

    @Test public void changingTheRosterDuringSetupClearsTheSchedule()
    {
        Tournament tournament = setup(4);
        tournament.generateSchedule(3, 2, false);
        assertFalse(tournament.getSchedule().isEmpty());
        tournament.addPlayer(new Player("Late", Color.BLUE));
        assertTrue(tournament.getSchedule().isEmpty());
        tournament.generateSchedule(4, 0, false);
        tournament.removePlayer(tournament.getPlayers().getFirst());
        assertTrue(tournament.getSchedule().isEmpty());
        assertEquals(4, tournament.getPlayers().size());
    }

    @Test public void anOddRosterNeedsAnEvenLength()
    {
        assertFalse(setup(1).canGenerate(0));
        assertFalse(setup(5).canGenerate(3));
        assertTrue(setup(5).canGenerate(4));
        assertTrue(setup(4).canGenerate(3));
        assertTrue("A bracket alone suits any roster", setup(5).canGenerate(0));
    }

    @Test public void setupChangesAreRefusedOnceStarted()
    {
        Tournament tournament = started(4, 3, 0, false);
        Schedule schedule = tournament.getSchedule();
        assertThrows(IllegalStateException.class, () -> tournament.addPlayer(new Player("Late", Color.BLUE)));
        assertThrows(IllegalStateException.class, () -> tournament.removePlayer(tournament.getPlayers().getFirst()));
        assertThrows(IllegalStateException.class, () -> tournament.generateSchedule(3, 0, false));
        assertThrows(IllegalStateException.class, tournament::clearSchedule);
        assertThrows(IllegalStateException.class, tournament::shuffleSeeds);
        assertThrows(UnsupportedOperationException.class, () -> tournament.getPlayers().removeFirst());
        assertSame(schedule, tournament.getSchedule());
        assertEquals(4, tournament.getPlayers().size());
    }

    @Test public void aWinningScoreIsUntiedAndReachesTheTarget()
    {
        assertTrue(Tournament.isWinningScore(11, 4, 11));
        assertTrue(Tournament.isWinningScore(3, 12, 11));
        assertFalse(Tournament.isWinningScore(11, 11, 11));
        assertFalse(Tournament.isWinningScore(10, 4, 11));
        assertTrue("With no target any lead wins", Tournament.isWinningScore(1, 0, 0));
        assertFalse(Tournament.isWinningScore(0, 0, 0));
    }

    @Test public void aRoundRobinWaitsForItsVictors()
    {
        Tournament tournament = started(5, 4, 0, false);
        assertFalse(tournament.isBracketOnly());
        playRoundRobin(tournament, new Random(1));
        assertNull(tournament.getCurrentGame());
        assertTrue(tournament.isAwaitingVictors());
        assertFalse(tournament.isDecided());
        assertFalse("More games can still be added", tournament.isEntryClosed());
        assertEquals(List.of(0, 0, 0, 0, 0), placements(tournament));
        assertEquals(List.of(), tournament.getPodium());

        tournament.awardVictors();
        assertEquals(List.of(1, 2, 3, 0, 0), placements(tournament));
        assertEquals(tournament.getPlayers().subList(0, 3), tournament.getPodium());
        assertTrue(tournament.getPlayers().stream().allMatch(Player::isEliminated));
        assertTrue(tournament.isDecided() && tournament.isEntryClosed());
        assertFalse(tournament.isAwaitingVictors());
    }

    @Test public void playoffsCanBeAddedAfterTheLastRoundRobinGame()
    {
        Tournament tournament = started(4, 3, 0, false);
        playRoundRobin(tournament, new Random(2));
        edit(tournament, tournament.getSchedule(), 4, true);
        assertFalse(tournament.isAwaitingVictors());
        assertTrue(tournament.isAwaitingPlayoffs());
        assertTrue(tournament.getCurrentGame().isPlayoff());
        // Taking them away again goes back to waiting for the victors.
        edit(tournament, tournament.getSchedule(), 0, false);
        assertTrue(tournament.isAwaitingVictors());
        assertNull(tournament.getCurrentGame());
    }

    @Test public void everyPlayoffSizeReachesACompletePodium()
    {
        Random random = new Random(3);
        for(int players = 2; players <= 9; players++)
            for(int spots = 2; spots <= players; spots++)
                for(boolean thirdPlaceGame : new boolean[] {false, true})
                    for(int gamesEach : new int[] {0, players - 1})
                    {
                        if(thirdPlaceGame && !Schedule.offersThirdPlaceGame(spots, players)) continue;
                        String name = players + " players, " + spots + " spots, third " + thirdPlaceGame + ", each " + gamesEach;
                        Tournament tournament = setup(players);
                        tournament.generateSchedule(gamesEach, spots, thirdPlaceGame);
                        if(gamesEach == 0) tournament.shuffleSeeds();
                        tournament.start();
                        assertEquals(name, gamesEach == 0, tournament.isBracketOnly());
                        playRoundRobin(tournament, random);
                        assertTrue(name, tournament.isAwaitingPlayoffs());
                        List<Player> seeds = List.copyOf(tournament.getPlayers());
                        Tournament.Matchup opening = gamesEach == 0 ? tournament.getOpeningMatchup() : null;
                        tournament.startPlayoffs();
                        if(opening != null) assertSame(name, opening.first(), tournament.getCurrentGame().getPlayerA());
                        if(opening != null) assertSame(name, opening.second(), tournament.getCurrentGame().getPlayerB());
                        assertTrue(name, tournament.isEntryClosed());
                        for(Player player : seeds)
                            assertEquals(name, !tournament.getSchedule().hasRemainingPlayoffGame(player), player.isEliminated());

                        int games = tournament.getSchedule().getNumGamesRemaining();
                        while(tournament.getCurrentGame() != null)
                        {
                            Game game = tournament.getCurrentGame();
                            boolean championship = game == tournament.getSchedule().getChampionshipGame();
                            assertEquals(name, championship, tournament.isAwaitingFinal());
                            if(championship) tournament.startFinal();
                            assertFalse(tournament.isAwaitingFinal());
                            assertFalse(name, tournament.isDecided());
                            play(tournament, random.nextBoolean() ? 11 : 4, 7);
                            assertEquals(name, --games, tournament.getSchedule().getNumGamesRemaining());
                        }
                        assertEquals("Seeds stay in order", seeds, tournament.getPlayers());
                        assertTrue(name, tournament.isDecided());
                        Game championship = tournament.getSchedule().getChampionshipGame();
                        List<Player> podium = tournament.getPodium();
                        assertSame(name, championship.getWinner(), podium.getFirst());
                        // Third needs a third player whom some game or the standings can place.
                        boolean placesThird = thirdPlaceGame || spots == 3 || (spots == 2 && players > 2 && gamesEach > 0);
                        assertEquals(name, placesThird ? 3 : 2, podium.size());
                        for(Player player : seeds) assertTrue(name, player.isEliminated());
                    }
    }

    @Test public void previewsAndCancelledChangesLeaveEverythingAlone()
    {
        Tournament tournament = started(5, 4, 4, true);
        for(int i = 0; i < 3; i++) play(tournament, 11, 5);
        Schedule schedule = tournament.getSchedule();
        Game current = tournament.getCurrentGame();
        List<Player> roster = List.copyOf(tournament.getPlayers());
        List<Player.Statistics> statistics = roster.stream().map(Player::statistics).toList();
        List<Game> games = allGames(schedule);

        tournament.previewAddition(new Player("New", Color.BLUE)).lengthOptions(4);
        RosterChange removal = tournament.previewRemoval(roster.getFirst());
        removal.lengthOptions(4);
        tournament.lengthOptions(4);
        tournament.previewLength(6);
        assertThrows("An odd length cannot suit five players", IllegalArgumentException.class,
            () -> tournament.apply(tournament.previewRemoval(roster.get(1)), -1));
        assertThrows(IllegalArgumentException.class,
            () -> tournament.apply(tournament.previewAddition(new Player("New", Color.BLUE)), -1));

        assertSame(schedule, tournament.getSchedule());
        assertSame(current, tournament.getCurrentGame());
        assertEquals(roster, tournament.getPlayers());
        assertEquals(statistics, roster.stream().map(Player::statistics).toList());
        assertEquals(games, allGames(schedule));
        assertEquals(4, schedule.getPlayoffPlayerCount());
        assertNotNull(schedule.getThirdPlaceGame());
    }

    private static List<Game> allGames(Schedule schedule)
    {
        List<Game> games = new ArrayList<>();
        for(int index = 0; schedule.getGame(index) != null; index++) games.add(schedule.getGame(index));
        return games;
    }

    @Test public void aNewcomerJoinsWithoutDisturbingResults()
    {
        Tournament tournament = started(4, 3, 2, false);
        Game played = tournament.getCurrentGame();
        play(tournament, 11, 5);
        Player newcomer = new Player("New", Color.BLUE);
        tournament.apply(tournament.previewAddition(newcomer), 4);
        assertTrue(tournament.getPlayers().contains(newcomer));
        assertTrue(allGames(tournament.getSchedule()).contains(played));
        assertEquals(1, tournament.getSchedule().getCountedGamesPlayed());
        assertEquals(2, tournament.getSchedule().getPlayoffPlayerCount());
        assertFalse(tournament.getCurrentGame().getPlayed());
        assertSame("The winner stays on top", played.getWinner(), tournament.getPlayers().getFirst());
    }

    @Test public void aDeparturesGamesStopCountingButEarlierStatisticsStay()
    {
        Tournament tournament = started(4, 3, 0, false);
        while(tournament.getCurrentGame() != null) play(tournament, 11, 5);
        tournament.awardVictors();
        tournament.end(false);
        List<Player> roster = List.copyOf(tournament.getPlayers());
        List<Player.Statistics> kept = roster.stream().map(Player::statistics).toList();
        assertTrue(kept.stream().allMatch(statistics -> statistics.gamesPlayed() == 3));

        tournament.generateSchedule(3, 0, false);
        tournament.start();
        Game first = tournament.getCurrentGame();
        Player departing = first.getPlayerA(), opponent = first.getPlayerB();
        play(tournament, 11, 5);
        tournament.apply(tournament.previewRemoval(departing), 2);
        assertFalse(tournament.getPlayers().contains(departing));
        assertEquals("Only this tournament's lost game is taken back", kept.get(roster.indexOf(opponent)), opponent.statistics());
        assertEquals(0, tournament.getSchedule().getCountedGamesPlayed());
        List<Game> discounted = tournament.getDiscountedInCurrentRound(departing);
        assertEquals(1, discounted.size());
        assertTrue(discounted.getFirst().isDiscounted());
    }

    @Test public void removalTrimsPlayoffsToTheRosterThatIsLeft()
    {
        Tournament tournament = started(4, 3, 4, true);
        tournament.apply(tournament.previewRemoval(tournament.getPlayers().getFirst()), 2);
        assertEquals(3, tournament.getSchedule().getPlayoffPlayerCount());
        assertNull(tournament.getSchedule().getThirdPlaceGame());
    }

    @Test public void aNewLengthKeepsPlayedGamesAndMovesToTheNextOne()
    {
        Tournament tournament = started(5, 4, 0, false);
        Game played = tournament.getCurrentGame();
        play(tournament, 11, 5);
        edit(tournament, tournament.previewLength(8), 2, false);
        assertTrue(played.getPlayed());
        assertTrue(allGames(tournament.getSchedule()).contains(played));
        assertEquals(5 * 8 / 2 - 1 + 1, tournament.getSchedule().getNumGamesRemaining());
        assertFalse(tournament.getCurrentGame().getPlayed());
        assertSame(tournament.getSchedule().getGame(tournament.getCurrentGameIndex()), tournament.getCurrentGame());
    }

    @Test public void movingTheNextGameChangesWhatIsPlayed()
    {
        Tournament tournament = started(5, 4, 0, false);
        Game first = tournament.getCurrentGame();
        Game second = tournament.getSchedule().getGame(1);
        assertFalse("Swapping later games changes nothing now", tournament.moveGame(3, 2));
        assertSame(first, tournament.getCurrentGame());
        assertTrue(tournament.moveGame(0, 2));
        assertSame(second, tournament.getCurrentGame());
    }

    @Test public void endingReturnsToSetupWithOrWithoutStatistics()
    {
        for(boolean clear : new boolean[] {true, false})
        {
            Tournament tournament = started(4, 3, 2, false);
            playRoundRobin(tournament, new Random(4));
            tournament.startPlayoffs();
            tournament.end(clear);
            assertFalse(tournament.isActive());
            assertTrue(tournament.getSchedule().isEmpty());
            assertNull(tournament.getCurrentGame());
            for(Player player : tournament.getPlayers())
            {
                assertFalse(player.isEliminated());
                assertEquals(0, player.getPlacement());
                assertEquals(clear ? 0 : 3, player.getGamesPlayed());
            }
        }
    }

    /** Plays the rest of the tournament, with the better seed winning every game. */
    private static void playToTheEnd(Tournament tournament)
    {
        while(tournament.getCurrentGame() != null) play(tournament, 11, 7);
    }

    @Test public void playersCanOnlyOptInOrOutBetweenTheRoundRobinAndThePlayoffs()
    {
        for(int spots : new int[] {0, 4})
        {
            Tournament tournament = setup(6);
            assertFalse(tournament.canChooseLineup());
            tournament.generateSchedule(5, spots, false);
            tournament.start();
            assertFalse(tournament.canChooseLineup());
            playRoundRobin(tournament, new Random(6));
            assertTrue(tournament.canChooseLineup());
            if(spots == 0) tournament.awardVictors();
            else tournament.startPlayoffs();
            assertFalse(tournament.canChooseLineup());
        }
        assertFalse("There are no results without a round robin", started(6, 0, 4, false).canChooseLineup());
    }

    @Test public void theBracketIsSeededWithWhoeverIsIn()
    {
        Tournament tournament = started(13, 12, 8, true);
        playRoundRobin(tournament, new Random(7));
        List<Player> standings = List.copyOf(tournament.getPlayers());
        List<Player.Statistics> statistics = standings.stream().map(Player::statistics).toList();
        PlayoffLineup lineup = tournament.previewLineup();
        lineup.optIn(standings.get(9));
        lineup.optOut(standings.get(4));
        assertEquals("A draft changes nothing", standings.subList(0, 8), tournament.previewLineup().getSeeds().subList(0, 8));
        tournament.applyEdit(tournament.getSchedule(), lineup);
        assertEquals(8, tournament.getSchedule().getPlayoffPlayerCount());
        assertTrue(standings.stream().noneMatch(Player::isEliminated));

        tournament.startPlayoffs();
        for(int i = 0; i < standings.size(); i++)
            assertEquals("Player " + (i + 1), List.of(4, 8, 10, 11, 12).contains(i), standings.get(i).isEliminated());
        playToTheEnd(tournament);
        assertEquals(3, tournament.getPodium().size());
        assertEquals("The table keeps its order", standings, tournament.getPlayers());
        assertEquals(statistics, standings.stream().map(Player::statistics).toList());
    }

    @Test public void optingOutOfTheFinalStillEarnsThirdFromTheStandings()
    {
        Tournament tournament = started(5, 4, 2, false);
        playRoundRobin(tournament, new Random(8));
        List<Player> standings = List.copyOf(tournament.getPlayers());
        PlayoffLineup lineup = tournament.previewLineup();
        lineup.optOut(standings.getFirst());
        tournament.applyEdit(tournament.getSchedule(), lineup);
        tournament.startPlayoffs();
        assertEquals(List.of(3, 0, 0, 0, 0), placements(tournament));
        assertSame(standings.get(1), tournament.getCurrentGame().getPlayerA());
        assertSame(standings.get(2), tournament.getCurrentGame().getPlayerB());
        playToTheEnd(tournament);
        assertEquals(List.of(standings.get(1), standings.get(2), standings.get(0)), tournament.getPodium());
    }

    @Test public void choicesLastUntilTheRoundRobinReopens()
    {
        Tournament tournament = started(6, 4, 4, false);
        playRoundRobin(tournament, new Random(9));
        List<Player> standings = List.copyOf(tournament.getPlayers());
        PlayoffLineup lineup = tournament.previewLineup();
        lineup.optOut(standings.getFirst());
        tournament.applyEdit(tournament.getSchedule(), lineup);
        edit(tournament, tournament.getSchedule(), 4, false);
        assertFalse("Changing the spots keeps the choice", tournament.previewLineup().isPlaying(standings.getFirst()));

        edit(tournament, tournament.previewLength(5), 4, false);
        assertFalse(tournament.canChooseLineup());
        playRoundRobin(tournament, new Random(10));
        assertEquals(4, tournament.getSchedule().getPlayoffPlayerCount());
        assertEquals(tournament.getPlayers(), tournament.previewLineup().getSeeds());

        lineup = tournament.previewLineup();
        lineup.optOut(tournament.getPlayers().getFirst());
        tournament.applyEdit(tournament.getSchedule(), lineup);
        tournament.apply(tournament.previewAddition(new Player("New", Color.BLUE)), 6);
        assertEquals(3, tournament.getSchedule().getPlayoffPlayerCount());
        playRoundRobin(tournament, new Random(11));
        assertEquals(tournament.getPlayers(), tournament.previewLineup().getSeeds());
    }

    @Test public void aSnapshotFindsChangedStandingsFromTheBottomUp()
    {
        Tournament tournament = started(5, 4, 0, false);
        playRoundRobin(tournament, new Random(5));
        StandingsSnapshot before = new StandingsSnapshot(tournament.getPlayers());
        assertEquals(List.of(), before.changedSince(tournament.getPlayers()));
        tournament.awardVictors();
        assertEquals(tournament.getPlayers().reversed(), before.changedSince(tournament.getPlayers()));
        assertEquals(List.of(), new StandingsSnapshot(tournament.getPlayers()).changedSince(tournament.getPlayers()));
    }
}
