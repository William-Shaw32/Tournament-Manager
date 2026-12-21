package data_classes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks who plays for third place, and who is given it, for each number of playoff spots. */
public class ThirdPlaceGameTest
{
    private static ArrayList<Player> roster(int size)
    {
        ArrayList<Player> players = new ArrayList<>();
        for(int i = 0; i < size; i++) players.add(new Player("Player " + (i + 1), Color.RED));
        return players;
    }

    private static Schedule roundRobin(List<Player> players, int spots, boolean thirdPlace)
    {
        Schedule schedule = new ScheduleBuilder(new ArrayList<>(players), 2 * (players.size() - 1)).build();
        schedule.setPlayoffs(spots, thirdPlace);
        return schedule;
    }

    @Test public void theOptionDependsOnSpotsAndPlayers()
    {
        assertTrue(Schedule.offersThirdPlaceGame(2, 4));
        assertFalse("Third and fourth are both needed", Schedule.offersThirdPlaceGame(2, 3));
        assertFalse(Schedule.offersThirdPlaceGame(0, 8));
        assertFalse("The semifinal loser is already third", Schedule.offersThirdPlaceGame(3, 8));
        assertTrue(Schedule.offersThirdPlaceGame(4, 4));
    }

    @Test public void withTwoSpotsThirdPlaysFourthBeforeTheFinal()
    {
        ArrayList<Player> players = roster(5);
        Schedule schedule = roundRobin(players, 2, true);
        assertEquals("Only two can still win", 2, schedule.getPlayoffPlayerCount());
        assertEquals(1, schedule.getPlayoffRounds().size());
        Schedule.Round finals = schedule.getPlayoffRounds().get(0);
        assertEquals("Finals", finals.getName());
        assertEquals(List.of(schedule.getThirdPlaceGame(), schedule.getChampionshipGame()), finals.getGames());
        assertFalse(schedule.getThirdPlaceGame().isReady());

        schedule.startPlayoffs(players);
        assertSame(players.get(0), schedule.getChampionshipGame().getPlayerA());
        assertSame(players.get(1), schedule.getChampionshipGame().getPlayerB());
        assertSame(players.get(2), schedule.getThirdPlaceGame().getPlayerA());
        assertSame(players.get(3), schedule.getThirdPlaceGame().getPlayerB());
        assertTrue(schedule.hasRemainingPlayoffGame(players.get(3)));
        assertFalse(schedule.hasRemainingPlayoffGame(players.get(4)));
        assertNull("The game decides third", schedule.getThirdFromStandings());
    }

    @Test public void theGameCanBeAddedAndRemovedWithoutReplacingTheFinal()
    {
        Schedule schedule = roundRobin(roster(4), 2, false);
        Game championship = schedule.getChampionshipGame();
        schedule.setPlayoffs(2, true);
        assertNotNull(schedule.getThirdPlaceGame());
        assertSame(championship, schedule.getChampionshipGame());
        schedule.setPlayoffs(2, false);
        assertNull(schedule.getThirdPlaceGame());
        assertSame(championship, schedule.getChampionshipGame());
        assertEquals("Final", schedule.getPlayoffRounds().get(0).getName());
    }

    @Test public void theStandingsDecideThirdOnlyWithTwoSpotsAndNoGame()
    {
        ArrayList<Player> players = roster(5);
        Schedule schedule = roundRobin(players, 2, false);
        assertNull("The standings can still change", schedule.getThirdFromStandings());
        schedule.startPlayoffs(players);
        assertSame(players.get(2), schedule.getThirdFromStandings());

        for(int spots = 3; spots <= 5; spots++)
        {
            Schedule larger = roundRobin(players, spots, false);
            larger.startPlayoffs(players);
            assertNull(larger.getThirdFromStandings());
        }
        Schedule bracketOnly = new Schedule();
        bracketOnly.setPlayoffs(2);
        bracketOnly.startPlayoffs(players);
        assertNull("Seeds are not standings", bracketOnly.getThirdFromStandings());
        ArrayList<Player> pair = roster(2);
        Schedule small = roundRobin(pair, 2, false);
        small.startPlayoffs(pair);
        assertNull(small.getThirdFromStandings());
    }

    @Test public void removingTheFourthPlayerDropsTheGameWithoutChangingTheOriginal()
    {
        ArrayList<Player> players = roster(4);
        Schedule schedule = roundRobin(players, 2, true);
        ArrayList<Player> remaining = new ArrayList<>(players.subList(0, 3));
        Schedule preview = schedule.withoutPlayer(players.get(3));
        preview.fitPlayoffsTo(3);
        assertNull(preview.getThirdPlaceGame());
        assertEquals(2, preview.getPlayoffPlayerCount());
        assertNotNull("A preview changes nothing", schedule.getThirdPlaceGame());
        assertEquals("Finals", schedule.getPlayoffRounds().get(0).getName());

        // The rebuild applies the same rule on its own.
        Schedule rebuilt = ScheduleRebuilder.rebuild(remaining, schedule.withoutPlayer(players.get(3)), 2, new Random(1));
        assertNull(rebuilt.getThirdPlaceGame());
        assertEquals(2, rebuilt.getPlayoffPlayerCount());
    }

    @Test public void removingAFifthPlayerKeepsTheGame()
    {
        ArrayList<Player> players = roster(5);
        Schedule schedule = roundRobin(players, 2, true);
        ArrayList<Player> remaining = new ArrayList<>(players.subList(0, 4));
        Schedule rebuilt = ScheduleRebuilder.rebuild(remaining, schedule.withoutPlayer(players.get(4)), 3, new Random(1));
        assertSame(schedule.getThirdPlaceGame(), rebuilt.getThirdPlaceGame());
        rebuilt.startPlayoffs(remaining);
        assertTrue(rebuilt.getThirdPlaceGame().isReady());
    }
}
