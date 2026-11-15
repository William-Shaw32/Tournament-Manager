package data_classes;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Random;
import org.junit.Test;

/** Review reproductions, plus regression coverage for corrected behavior. */
public class AddPlayerReviewTest
{
    @Test public void reopenedRoundOrderingIgnoresResultsAlreadyPlayedInLaterRound()
    {
        var roster = TournamentProgressTest.roster(5);
        var history = new ArrayList<Game>();
        // A full round on A,B,C,D, followed by A-B in the next partial round.
        // A/B have four appearances, C/D three. The newcomer E has none.
        for(int[] pair : new int[][] {{0,1}, {0,2}, {1,3}, {0,3}, {1,2}, {2,3}, {0,1}})
        {
            Game game = new Game(roster.get(pair[0]), roster.get(pair[1]));
            game.markPlayed();
            history.add(game);
        }
        Schedule old = new Schedule(history, 6);
        Schedule rebuilt = ScheduleRebuilder.rebuild(roster, old, 6, new Random(0));
        Game next = rebuilt.getGame(rebuilt.nextUnplayedIndex(0));
        // Current bug: A-E is chosen. C-E or D-E has fewer actual prior appearances
        // and neither C nor D played in the latest actual game A-B.
        assertTrue(next.getPlayerA() == roster.get(0) || next.getPlayerB() == roster.get(0));
        assertTrue(next.getPlayerA() == roster.get(4) || next.getPlayerB() == roster.get(4));
    }

    @Test public void rebuildingPreliminariesPreservesManualFinalsOrder()
    {
        var roster = TournamentProgressTest.roster(5);
        Schedule old = TournamentProgressTest.fixture(roster, 4, 2, 1, false);
        old.setPlayoffs(4, true);
        int finalIndex = old.getNumRounds() - 1;
        int start = old.getRoundStartIndex(finalIndex);
        old.changeGameIndex(start + 1, start); // Championship before third place.
        assertSame(old.getChampionshipGame(), old.getGamesInRound(finalIndex).getFirst());
        Schedule rebuilt = ScheduleRebuilder.rebuild(roster, old, 2, new Random(0));
        assertSame(old.getChampionshipGame(), rebuilt.getGamesInRound(rebuilt.getNumRounds() - 1).getFirst());
        assertSame(old.getChampionshipGame(), rebuilt.getChampionshipGame());
        assertSame(old.getThirdPlaceGame(), rebuilt.getThirdPlaceGame());
    }

    @Test public void retainedBracketUsesNewStandingsAndKeepsWinnerConnections()
    {
        var roster = TournamentProgressTest.roster(9);
        Schedule old = TournamentProgressTest.fixture(roster, 8, 2, 1, false);
        old.setPlayoffs(8, true);
        int openingRound = old.getRoundRobinRounds().size();
        int opening = old.getRoundStartIndex(openingRound);
        old.changeGameIndex(opening + 3, opening);
        Schedule rebuilt = ScheduleRebuilder.rebuild(roster, old, 2, new Random(0));
        var previousRounds = old.getPlayoffRounds();
        var newRounds = rebuilt.getPlayoffRounds();
        for(int round = 0; round < previousRounds.size(); round++)
            assertEquals(previousRounds.get(round).getGames(), newRounds.get(round).getGames());

        // A newcomer can qualify: retained slots must resolve from the new standings.
        var qualifiers = new ArrayList<>(roster);
        java.util.Collections.rotate(qualifiers, 1);
        rebuilt.startPlayoffs(qualifiers);
        boolean newcomerFound = false;
        for(Schedule.Round round : newRounds)
            for(Game game : round.getGames())
            {
                assertTrue("Winner/loser connections resolve in order", game.isReady());
                newcomerFound |= game.getPlayerA() == roster.get(8) || game.getPlayerB() == roster.get(8);
                game.finish(game.getPlayerA());
            }
        assertTrue(newcomerFound);
        assertNotNull(rebuilt.getChampionshipGame().getWinner());
        assertNotNull(rebuilt.getThirdPlaceGame().getWinner());
    }

    @Test public void scheduleReorderingDoesNotKeepScatteredPlayedGamesInTheirSlots()
    {
        var roster = TournamentProgressTest.roster(4);
        Schedule schedule = new ScheduleBuilder(roster, 3).build();
        Game fixed = schedule.getGame(2);
        fixed.markPlayed();
        // Neither source nor target is the played entry, yet it shifts as a side effect.
        schedule.changeGameIndex(4, 1);
        assertSame(fixed, schedule.getGame(3));
        assertNotSame(fixed, schedule.getGame(2));
    }
}
