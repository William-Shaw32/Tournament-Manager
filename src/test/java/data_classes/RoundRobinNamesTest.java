package data_classes;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks that round robin rounds are only numbered when a schedule has more than one. */
public class RoundRobinNamesTest
{
    private static ArrayList<Player> roster(int size)
    {
        ArrayList<Player> players = new ArrayList<>();
        for(int i = 0; i < size; i++) players.add(new Player("Player " + (i + 1), Color.RED));
        return players;
    }

    private static List<String> roundRobinNames(Schedule schedule)
    {
        List<String> names = new ArrayList<>();
        for(int i = 0; i < schedule.getRoundRobinRounds().size(); i++) names.add(schedule.getRoundName(i));
        return names;
    }

    @Test public void aSingleRoundIsNotNumbered()
    {
        assertEquals(List.of("Round Robin"), roundRobinNames(new ScheduleBuilder(roster(4), 3).build()));
        // A partial round on its own is still the only round.
        assertEquals(List.of("Round Robin"), roundRobinNames(new ScheduleBuilder(roster(5), 2).build()));
    }

    @Test public void severalRoundsAreNumbered()
    {
        assertEquals(List.of("Round Robin 1", "Round Robin 2"), roundRobinNames(new ScheduleBuilder(roster(4), 6).build()));
    }

    @Test public void aRebuildNamesItsRoundsForTheirNewCount()
    {
        ArrayList<Player> players = roster(4);
        Schedule single = new ScheduleBuilder(players, 3).build();
        single.getGame(0).finish(11, 5);
        assertEquals(List.of("Round Robin 1", "Round Robin 2"), roundRobinNames(ScheduleRebuilder.rebuild(players, single, 6)));

        Schedule twice = new ScheduleBuilder(players, 6).build();
        twice.getGame(0).finish(11, 5);
        assertEquals(List.of("Round Robin"), roundRobinNames(ScheduleRebuilder.rebuild(players, twice, 3)));
    }
}
