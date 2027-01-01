package ui.main;

import static org.junit.Assert.*;

import java.util.List;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Player;
import org.junit.Test;

/** Opting players in and out with the tags beside the players table. */
public class PlayoffTagsUiTest extends MainScreenTest
{
    /** Plays a round robin to its end and waits for the tags, if there are any. */
    private static MainController afterRoundRobin(Stage stage, int players, int gamesEach, int spots, boolean thirdPlaceGame)
    {
        MainController controller = main(stage);
        for(int i = 0; i < players; i++) button(controller, "addPlayerButton").fire();
        spinner(controller, "gamesEachSpinner").getValueFactory().setValue(gamesEach);
        spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(spots);
        ((CheckBox)node(controller, "thirdPlaceGameCheckBox")).setSelected(thirdPlaceGame);
        button(controller, "generateScheduleButton").fire();
        startTournament(stage, controller);
        assertFalse("Nobody can opt out during the round robin", tagsShown(controller));
        while(!tournament(controller).canChooseLineup())
        {
            spinner(controller, "player1Spinner").getValueFactory().setValue(11);
            button(controller, "endGameButton").fire();
        }
        settle(controller);
        return controller;
    }

    private static void settle(MainController controller)
    {
        settleScoreboard();
        for(int step = 0; step < 60 && (reorderPlaying(controller) || awardPlaying(controller)); step++) letAnimationRun(0.05);
        letAnimationRun(0.4);
    }

    private static boolean tagsShown(MainController controller)
    {
        Group overlay = node(controller, "playoffTags");
        return overlay.isVisible();
    }

    private static Button tag(MainController controller, Player player)
    {
        Group overlay = node(controller, "playoffTags");
        return overlay.getChildren().stream().map(Button.class::cast)
            .filter(tag -> tag.getUserData() == player).findFirst().orElseThrow();
    }

    /** What every tag says, from the top of the table to the bottom, with I for a player who is in. */
    private static String who(MainController controller)
    {
        StringBuilder who = new StringBuilder();
        for(Player player : players(controller))
            who.append("Opt Out".equals(tag(controller, player).getText()) ? 'I' : '-');
        return who.toString();
    }

    private static Bounds bounds(Node node) { return node.localToScene(node.getLayoutBounds()); }

    @Test public void tagsOptPlayersInAndOutUntilThePlayoffsStart() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = afterRoundRobin(stage, 7, 2, 4, false);
                List<Player> standings = List.copyOf(players(controller));
                assertTrue(tagsShown(controller));
                assertEquals("IIII---", who(controller));

                tag(controller, standings.get(5)).fire();
                assertEquals("IIII-I-", who(controller));
                assertEquals(5, (int)spinner(controller, "playersAdvancingSpinner").getValue());
                assertEquals(5, schedule(controller).getPlayoffPlayerCount());
                tag(controller, standings.get(1)).fire();
                assertEquals("I-II-I-", who(controller));
                assertEquals(4, (int)spinner(controller, "playersAdvancingSpinner").getValue());
                assertTrue("The spots still need Modify", spinner(controller, "playersAdvancingSpinner").isDisabled());
                assertTrue("Nobody is out until the playoffs start", standings.stream().noneMatch(Player::isEliminated));
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                assertFalse(button(controller, "endGameButton").isDisabled());
                letAnimationRun(0.3);
                assertTrue(tagsShown(controller));

                button(controller, "endGameButton").fire();
                assertTrue("Out of reach at once", ((Group)node(controller, "playoffTags")).isMouseTransparent());
                for(int i = 0; i < standings.size(); i++)
                    assertEquals(List.of(1, 4, 6).contains(i), standings.get(i).isEliminated());
                Stage intro = skipPlayoffIntro(stage, controller);
                int[] seeds = {0, 2, 3, 5};
                for(int seed = 1; seed <= seeds.length; seed++)
                    assertEquals(standings.get(seeds[seed - 1]).getName(),
                        ((Label)intro.getScene().lookup("#playoffSeed" + seed)).getText());
                continuePlayoffIntro(stage, intro);
                assertFalse(tagsShown(controller));
            }
            finally { stage.close(); }
        });
    }

    @Test public void modifyLocksTheTagsWhileTheyFollowTheSpinner() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = afterRoundRobin(stage, 5, 2, 4, false);
                List<Player> standings = List.copyOf(players(controller));
                tag(controller, standings.get(0)).fire();
                assertEquals("-III-", who(controller));

                button(controller, "generateScheduleButton").fire();
                assertTrue(standings.stream().allMatch(player -> tag(controller, player).isDisabled()));
                step(spinner(controller, "playersAdvancingSpinner"), true);
                assertEquals("-IIII", who(controller));
                step(spinner(controller, "playersAdvancingSpinner"), true);
                assertEquals("IIIII", who(controller));
                step(spinner(controller, "playersAdvancingSpinner"), false);
                assertEquals("IIII-", who(controller));
                assertEquals("Only a draft so far", 3, schedule(controller).getPlayoffPlayerCount());
                button(controller, "generateScheduleButton").fire();
                assertEquals(4, schedule(controller).getPlayoffPlayerCount());
                assertEquals("IIII-", who(controller));
                assertTrue(standings.stream().noneMatch(player -> tag(controller, player).isDisabled()));
            }
            finally { stage.close(); }
        });
    }

    @Test public void tagsArriveWithTheFirstPlayoffSpots() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = afterRoundRobin(stage, 5, 2, 0, false);
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                assertFalse("There is no bracket to join", tagsShown(controller));
                button(controller, "generateScheduleButton").fire();
                step(spinner(controller, "playersAdvancingSpinner"), true);
                button(controller, "generateScheduleButton").fire();
                settle(controller);
                assertTrue(tagsShown(controller));
                assertEquals("II---", who(controller));
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
            }
            finally { stage.close(); }
        });
    }

    @Test public void aThirdPlaceGameKeepsFourPlayersAndSaysWhy() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = afterRoundRobin(stage, 6, 2, 5, true);
                List<Player> standings = List.copyOf(players(controller));
                tag(controller, standings.get(4)).fire();
                assertEquals("IIII--", who(controller));
                tag(controller, standings.get(2)).fire();
                assertEquals("IIII--", who(controller));
                assertEquals(4, schedule(controller).getPlayoffPlayerCount());
                assertTrue(root(stage).lookupAll(".schedule-lock-text").stream()
                    .anyMatch(text -> ((Label)text).getText().equals("A 3rd Place Game needs at least 4 players")));
                tag(controller, standings.get(5)).fire();
                tag(controller, standings.get(2)).fire();
                assertEquals("II-I-I", who(controller));
                assertNotNull(schedule(controller).getThirdPlaceGame());
                assertTrue(((CheckBox)node(controller, "thirdPlaceGameCheckBox")).isSelected());
            }
            finally { stage.close(); }
        });
    }

    @Test public void tagsStayOnTheTableAndClearOfTheButtons() throws Exception
    {
        onFxThread(90, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = afterRoundRobin(stage, 13, 2, 8, false);
                TableView<Player> table = node(controller, "playersTableView");
                for(double[] size : new double[][] {{1280, 649}, {1366, 697}, {1536, 793}, {1920, 1000}})
                {
                    resize(stage, size[0], size[1]);
                    String at = " at " + size[0] + " wide";
                    table.scrollTo(0);
                    letAnimationRun(0.3);
                    Bounds first = bounds(tag(controller, players(controller).getFirst()));
                    assertEquals("Stuck to the table" + at, bounds(table).getMaxX(), first.getMinX(), 1.5);
                    Node row = table.lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                        .filter(cell -> cell.getItem() == players(controller).getFirst()).findFirst().orElseThrow();
                    assertEquals("Just below the top of its row" + at, bounds(row).getMinY() + 8, first.getMinY(), 1);
                    for(String id : List.of("endGameButton", "startEndTournamentButton"))
                    {
                        double gap = bounds(button(controller, id)).getMinX() - first.getMaxX();
                        assertTrue(id + " is " + gap + " from the tags" + at, gap >= 14.5);
                    }
                    Button start = button(controller, "endGameButton");
                    assertEquals("Start Playoffs", ((Text)start.lookup(".text")).getText());
                    assertTrue("The field stays on the panel" + at, bounds(node(controller, "scoreToWinTextField")).getMaxX()
                        <= bounds(node(controller, "scoreboardPanel")).getMaxX() + 1);

                    table.scrollTo(12);
                    letAnimationRun(0.3);
                    Button last = tag(controller, players(controller).getLast());
                    assertTrue("The last tag scrolls in with its row" + at, last.isVisible());
                    assertTrue(bounds(last).getMaxY() <= bounds(table).getMaxY() + 1);
                }
                resize(stage, 1280, 649);
                double beside = bounds(button(controller, "endGameButton")).getMinX();
                button(controller, "endGameButton").fire();
                letAnimationRun(0.4);
                assertTrue("The buttons slide back", bounds(button(controller, "endGameButton")).getMinX() < beside - 20);
            }
            finally { stage.close(); }
        });
    }
}
