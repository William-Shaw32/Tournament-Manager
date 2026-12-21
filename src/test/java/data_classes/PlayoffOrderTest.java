package data_classes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks that each playoff round is ordered by rest once its players are known. */
public class PlayoffOrderTest
{
    private static ArrayList<Player> roster(int size)
    {
        ArrayList<Player> players = new ArrayList<>();
        for(int i = 0; i < size; i++) players.add(new Player("Player " + (i + 1), Color.RED));
        return players;
    }

    private static void play(Game game)
    {
        game.finish(11, 5);
    }

    private static boolean hasPlayer(Game game, Player player)
    {
        return game.getPlayerA() == player || game.getPlayerB() == player;
    }

    private static boolean sharesPlayer(Game first, Game second)
    {
        return hasPlayer(first, second.getPlayerA()) || hasPlayer(first, second.getPlayerB());
    }

    /** Orders the round about to begin, as the app does when the playoffs start and after every game. */
    private static void order(Schedule schedule)
    {
        int round = schedule.getPlayoffRoundToOrder();
        if(round >= 0) schedule.orderPlayoffRound(round);
    }

    /** Jack and Gavin played the last round robin game, then qualified first and fourth. */
    @Test public void theSemifinalOfTheLastTwoToPlayGoesSecond()
    {
        for(int trial = 0; trial < 40; trial++)
        {
            ArrayList<Player> players = roster(4);
            Player jack = players.get(0), will = players.get(1), kevin = players.get(2), gavin = players.get(3);
            ArrayList<Game> games = new ArrayList<>(List.of(new Game(kevin, jack), new Game(will, gavin), new Game(will, jack),
                new Game(gavin, kevin), new Game(will, kevin), new Game(gavin, jack)));
            Schedule schedule = new Schedule(games, 6);
            schedule.setPlayoffs(4);
            for(int i = 0; i < 5; i++) play(schedule.getGame(i));
            play(schedule.getGame(5));
            assertEquals("Nothing is ordered before the playoffs start", -1, schedule.getPlayoffRoundToOrder());
            schedule.startPlayoffs(List.of(jack, will, kevin, gavin));
            assertEquals(1, schedule.getPlayoffRoundToOrder());
            order(schedule);
            Game first = schedule.getGame(6), second = schedule.getGame(7);
            assertTrue("Will and Kevin play first", hasPlayer(first, will) && hasPlayer(first, kevin));
            assertTrue("Jack and Gavin rest", hasPlayer(second, jack) && hasPlayer(second, gavin));
        }
    }

    /** Plays whole tournaments of every bracket size, including byes. */
    @Test public void nobodyOpensARoundStraightAfterPlayingWhenAnotherGameCan()
    {
        for(int spots = 3; spots <= 17; spots++)
            for(int trial = 0; trial < 60; trial++)
            {
                ArrayList<Player> players = roster(18);
                Schedule schedule = new ScheduleBuilder(players, 3).build();
                schedule.setPlayoffs(spots, spots >= 4);
                int start = schedule.getRoundStartIndex(1);
                for(int i = 0; i < start; i++) play(schedule.getGame(i));
                schedule.startPlayoffs(players);
                order(schedule);
                Game previous = schedule.getGame(start - 1);
                for(int round = 1; round < schedule.getNumRounds(); round++)
                {
                    List<Game> games = schedule.getGamesInRound(round);
                    Game before = previous;
                    boolean finalRound = round == schedule.getNumRounds() - 1;
                    if(!finalRound && games.stream().anyMatch(game -> !sharesPlayer(game, before)))
                        assertFalse(spots + " spots, round " + round, sharesPlayer(games.getFirst(), before));
                    if(finalRound && spots >= 4) assertTrue("Third place stays first", games.getFirst().isThirdPlace());
                    for(Game game : games)
                    {
                        if(Math.random() < 0.5) play(game);
                        else game.finish(5, 11);
                        previous = game;
                        order(schedule);
                    }
                }
                assertEquals(0, schedule.getNumGamesRemaining());
            }
    }

    /** With seven spots, the top seed's bye gives their semifinal the fewest games played. */
    @Test public void aByeGoesFirstUnlessItsOpponentJustPlayed()
    {
        for(boolean opponentLast : new boolean[] {false, true})
        {
            ArrayList<Player> players = roster(8);
            Schedule schedule = new ScheduleBuilder(players, 7).build();
            schedule.setPlayoffs(7);
            for(Game game : schedule.getGamesInRound(0)) play(game);
            schedule.startPlayoffs(players);
            List<Game> opening = schedule.getGamesInRound(1);
            Game fourAndFive = opening.stream().filter(game -> hasPlayer(game, players.get(3))).findFirst().orElseThrow();
            if(!opponentLast) play(fourAndFive);
            for(Game game : opening) if(game != fourAndFive) play(game);
            if(opponentLast) play(fourAndFive);
            order(schedule);
            assertEquals(!opponentLast, hasPlayer(schedule.getGamesInRound(2).getFirst(), players.get(0)));
        }
    }

    /** A late joiner reopens the first round robin, so the last game on the list is not the last one played. */
    @Test public void restFollowsTheOrderGamesWerePlayedIn()
    {
        for(int trial = 0; trial < 40; trial++)
        {
            ArrayList<Player> players = roster(4);
            Player a = players.get(0), b = players.get(1), c = players.get(2), d = players.get(3);
            ArrayList<Game> games = new ArrayList<>(List.of(new Game(a, d), new Game(a, b), new Game(c, d),
                new Game(a, c), new Game(b, d), new Game(b, c)));
            Schedule schedule = new Schedule(games, 6);
            schedule.setPlayoffs(4);
            for(int i = 1; i < 6; i++) play(schedule.getGame(i));
            play(schedule.getGame(0)); // First on the list, but played last.
            schedule.startPlayoffs(players);
            order(schedule);
            assertTrue("Seeds 2 and 3 have rested longer", hasPlayer(schedule.getGame(6), b));
        }
    }

    /** Tries to move the last game of a round to the front, and reports whether it moved. */
    private static boolean canMove(Schedule schedule, int round)
    {
        List<Game> before = schedule.getGamesInRound(round);
        int start = schedule.getRoundStartIndex(round);
        schedule.changeGameIndex(start + before.size() - 1, start);
        return !before.equals(schedule.getGamesInRound(round));
    }

    @Test public void aWholeRoundStaysLockedUntilAllItsPlayersAreKnown()
    {
        ArrayList<Player> players = roster(8);
        Schedule schedule = new ScheduleBuilder(players, 7).build();
        schedule.setPlayoffs(6, true);
        assertTrue("Round robin games always have their players", canMove(schedule, 0));
        assertFalse(canMove(schedule, 1));
        for(Game game : schedule.getGamesInRound(0)) play(game);
        order(schedule);
        assertFalse("Still only seeds", canMove(schedule, 1));
        schedule.startPlayoffs(players);
        assertTrue("The seeds are assigned", canMove(schedule, 1));

        List<Game> opening = schedule.getGamesInRound(1);
        play(opening.getFirst());
        assertEquals("One semifinal has both players", 1,
            schedule.getGamesInRound(2).stream().filter(Game::isReady).count());
        assertFalse("but the round is still locked", canMove(schedule, 2));
        play(opening.getLast());
        order(schedule);
        assertTrue(canMove(schedule, 2));

        assertFalse(canMove(schedule, 3));
        for(Game game : schedule.getGamesInRound(2)) play(game);
        assertTrue("The final can go before third place", canMove(schedule, 3));
    }

    /** The higher seed of each game in a round, in play order. */
    private static List<Integer> topSeeds(Schedule schedule, int round)
    {
        return schedule.getGamesInRound(round).stream().map(game -> game.getSlotA().getSeed()).toList();
    }

    @Test public void undecidedRoundsFollowTheBracketFromTopToBottom()
    {
        Schedule schedule = new Schedule();
        schedule.setPlayoffs(8, true);
        assertEquals(List.of(1, 4, 2, 3), topSeeds(schedule, 0));
        List<Game> quarterfinals = schedule.getGamesInRound(0), semifinals = schedule.getGamesInRound(1);
        for(int i = 0; i < 2; i++)
        {
            assertSame(quarterfinals.get(2 * i), semifinals.get(i).getSlotA().getSourceGame());
            assertSame(quarterfinals.get(2 * i + 1), semifinals.get(i).getSlotB().getSourceGame());
        }
        assertTrue("Third place still comes first", schedule.getGamesInRound(2).getFirst().isThirdPlace());

        Schedule byes = new Schedule();
        byes.setPlayoffs(6);
        assertEquals("Byes are skipped", List.of(4, 3), topSeeds(byes, 0));
    }

    @Test public void withNoRoundRobinTheFirstRoundIsLockedUntilTheTournamentStarts()
    {
        Schedule schedule = new Schedule();
        schedule.setPlayoffs(8);
        assertFalse("The seeds may still be shuffled", canMove(schedule, 0));
        assertEquals(List.of(1, 4, 2, 3), topSeeds(schedule, 0));
        schedule.startPlayoffs(roster(8));
        assertTrue(canMove(schedule, 0));
    }

    /** Someone can still join after the round robin ends, so nothing is ordered until the playoffs start. */
    @Test public void theFirstRoundKeepsBracketOrderUntilThePlayoffsStart()
    {
        ArrayList<Player> players = roster(4);
        Player a = players.get(0), b = players.get(1), c = players.get(2), d = players.get(3);
        Schedule schedule = new Schedule(new ArrayList<>(List.of(new Game(a, b), new Game(c, d), new Game(a, c),
            new Game(b, d), new Game(b, c), new Game(a, d))), 6);
        schedule.setPlayoffs(4, true);
        for(Game game : schedule.getGamesInRound(0)) play(game);
        order(schedule);
        assertEquals(List.of(1, 2), topSeeds(schedule, 1));
        schedule.startPlayoffs(players);
        order(schedule);
        assertEquals("Seeds 1 and 4 just played", List.of(2, 1), topSeeds(schedule, 1));
    }

    @Test public void onlyARoundAboutToBeginIsOrdered()
    {
        ArrayList<Player> players = roster(8);
        Schedule schedule = new ScheduleBuilder(players, 7).build();
        schedule.setPlayoffs(8, true);
        for(Game game : schedule.getGamesInRound(0)) play(game);
        schedule.startPlayoffs(players);
        order(schedule);
        List<Game> quarterfinals = schedule.getGamesInRound(1);
        play(quarterfinals.getFirst());
        assertEquals("A round under way keeps its order", -1, schedule.getPlayoffRoundToOrder());
        assertSame(quarterfinals.get(1), schedule.getGamesInRound(1).get(1));
        for(Game game : quarterfinals) if(!game.getPlayed()) play(game);
        assertEquals(2, schedule.getPlayoffRoundToOrder());
        for(Game game : schedule.getGamesInRound(2)) play(game);
        assertEquals("The final round is never ordered", -1, schedule.getPlayoffRoundToOrder());

        Schedule bracketOnly = new Schedule();
        bracketOnly.setPlayoffs(8);
        assertEquals("With no games played, bracket order stands", -1, bracketOnly.getPlayoffRoundToOrder());
    }
}
