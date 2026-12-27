package ui.main;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import model.Game;
import model.Schedule;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.VirtualFlow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.Test;

/** Picking up games in the schedule and dropping them in a new place. */
public class ScheduleDragUiTest extends MainScreenTest
{
    private static javafx.geometry.Point2D rowCenter(ListView<Game> list, int row)
    {
        var viewport = list.lookup(".clipped-container");
        var bounds = viewport.localToScene(viewport.getLayoutBounds());
        return new javafx.geometry.Point2D(bounds.getCenterX(), bounds.getMinY() + (row + 0.5) * list.getFixedCellSize());
    }

    private static void mouse(ListView<Game> list, javafx.event.EventType<javafx.scene.input.MouseEvent> type,
        double x, double y)
    {
        var target = list.lookup(".clipped-container");
        javafx.event.Event.fireEvent(pressedCell == null ? target : pressedCell,
            new javafx.scene.input.MouseEvent(type, x, y, x, y, javafx.scene.input.MouseButton.PRIMARY, 1,
                false, false, false, false, type != javafx.scene.input.MouseEvent.MOUSE_RELEASED,
                false, false, false, false, false, null));
    }

    private static javafx.scene.Node pressedCell;

    private static void grab(ListView<Game> list, int row)
    {
        var flow = (VirtualFlow<?>)list.lookup(".virtual-flow");
        pressedCell = flow.getVisibleCell(row);
        var center = rowCenter(list, row);
        mouse(list, javafx.scene.input.MouseEvent.MOUSE_PRESSED, center.getX(), center.getY());
        mouse(list, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, center.getX(), center.getY() + 5);
    }

    private static void holdOver(ListView<Game> list, double x, double y)
    {
        mouse(list, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, x, y);
        letAnimationRun(0.28);
    }

    private static void release(ListView<Game> list, double x, double y)
    {
        mouse(list, javafx.scene.input.MouseEvent.MOUSE_RELEASED, x, y);
        pressedCell = null;
        letAnimationRun(0.3);
    }

    @Test public void heldGameOpensRealSlotsAndHeightFollowsThemUntilDropped() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 5, 4);
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                Schedule schedule = schedule(controller);
                var original = new ArrayList<>(list.getItems());
                assertEquals(10, original.size());
                double fullHeight = list.getHeight();
                Game moved = original.get(1);

                grab(list, 1);
                assertNotNull("The real row is replaced by a lifted game", stage.getScene().getRoot().lookup(".schedule-drag-row"));
                var target = rowCenter(list, 4);
                holdOver(list, target.getX(), target.getY());
                assertSame("The other rows open a slot", moved, list.getItems().get(4));
                assertEquals("The schedule waits for the drop", original, schedule.getGamesInRound(0));
                assertEquals(fullHeight, list.getHeight(), 1);

                var outside = list.localToScene(list.getLayoutBounds());
                holdOver(list, outside.getMinX() - 400, target.getY());
                assertEquals(9, list.getItems().size());
                assertFalse(list.getItems().contains(moved));
                assertEquals("Closing the slot removes a row of height", fullHeight - list.getFixedCellSize(), list.getHeight(), 1);

                var back = rowCenter(list, 6);
                holdOver(list, back.getX(), back.getY());
                assertSame(moved, list.getItems().get(6));
                assertEquals(fullHeight, list.getHeight(), 1);

                release(list, back.getX(), back.getY());
                assertNull(stage.getScene().getRoot().lookup(".schedule-drag-row"));
                assertSame(moved, schedule.getGame(6));
                assertEquals(schedule.getGamesInRound(0), list.getItems());
                for(var node : list.lookupAll(".list-cell")) assertEquals(0, node.getTranslateY(), 0.01);
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void releasingOutsideOrEscapeRestoresOrderAndShortRoundsKeepSixSlots() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 4, 3);
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                Schedule schedule = schedule(controller);
                var original = new ArrayList<>(list.getItems());
                assertEquals(6, original.size());
                double minimum = list.getMinHeight();
                assertEquals(minimum, list.getHeight(), 1);

                grab(list, 2);
                var outside = list.localToScene(list.getLayoutBounds());
                double awayX = outside.getMinX() - 400;
                holdOver(list, awayX, outside.getCenterY());
                assertEquals(5, list.getItems().size());
                assertEquals("The schedule never drops below six slots", minimum, list.getHeight(), 1);
                release(list, awayX, outside.getCenterY());
                assertEquals(original, list.getItems());
                assertEquals(original, schedule.getGamesInRound(0));

                grab(list, 0);
                var target = rowCenter(list, 5);
                holdOver(list, target.getX(), target.getY());
                assertSame(original.get(0), list.getItems().get(5));
                javafx.event.Event.fireEvent(list, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.ESCAPE, false, false, false, false));
                pressedCell = null;
                letAnimationRun(0.3);
                assertEquals(original, list.getItems());
                assertEquals(original, schedule.getGamesInRound(0));
                assertNull(stage.getScene().getRoot().lookup(".schedule-drag-row"));
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void reorderingTheCurrentGamePlaysTheScoreboardSwap() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                letAnimationRun(0.1);
                Schedule schedule = schedule(controller);
                Game moved = list.getItems().get(3);
                Label firstCard = node(controller, "player1ScoreLabel");
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");

                grab(list, 3);
                var top = rowCenter(list, 0);
                holdOver(list, top.getX(), top.getY());
                assertFalse("Nothing swaps until the drop", scoreboardPlaying(controller));
                mouse(list, javafx.scene.input.MouseEvent.MOUSE_RELEASED, top.getX(), top.getY());
                pressedCell = null;

                assertSame(moved, schedule.getGame(0));
                assertSame(moved, currentGame(controller));
                assertEquals(moved.getPlayerA().getName(), firstCard.getText());
                assertTrue("The swap uses the scoreboard transition", scoreboardPlaying(controller));
                assertEquals(0, firstScore.getEditor().getOpacity(), 0.01);
                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertEquals(1, firstScore.getEditor().getOpacity(), 0.01);
                letAnimationRun(0.25);
                assertNull(stage.getScene().getRoot().lookup(".schedule-drag-row"));
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void longRoundAutoScrollsAndDropsIntoTheScrolledSlot() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 9, 8);
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                Schedule schedule = schedule(controller);
                assertEquals(36, list.getItems().size());
                double cappedHeight = list.getHeight();
                assertTrue("The round must overflow", cappedHeight < 36 * list.getFixedCellSize());
                var flow = (VirtualFlow<?>)list.lookup(".virtual-flow");
                int visibleRows = flow.getLastVisibleCell().getIndex() + 1;
                Game moved = list.getItems().get(1);

                grab(list, 1);
                var viewport = list.lookup(".clipped-container");
                var visible = viewport.localToScene(viewport.getLayoutBounds());
                mouse(list, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, visible.getCenterX(), visible.getMaxY() - 3);
                letAnimationRun(1.0);
                int slot = list.getItems().indexOf(moved);
                assertTrue("Holding at the edge should scroll to later slots", slot >= visibleRows);
                assertTrue(flow.getFirstVisibleCell().getIndex() > 0);
                assertEquals(cappedHeight, list.getHeight(), 1);

                release(list, visible.getCenterX(), visible.getMaxY() - 3);
                int dropped = schedule.getGamesInRound(0).indexOf(moved);
                assertTrue(dropped >= slot);
                assertEquals(schedule.getGamesInRound(0), list.getItems());
                assertEquals(36, list.getItems().size());
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void activeScoreLocksCurrentGameWithTimedNoticeInsteadOfAlert() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                letAnimationRun(0.1);
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                Schedule schedule = schedule(controller);
                Game current = schedule.getGame(0);
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                int windows = Window.getWindows().size();

                grab(list, 0);
                var top = rowCenter(list, 0);
                release(list, top.getX(), top.getY());
                assertNull("The current game cannot be lifted", stage.getScene().getRoot().lookup(".schedule-drag-row"));
                assertEquals("No alert window opens", windows, Window.getWindows().size());
                var message = (Label)stage.getScene().getRoot().lookup(".schedule-lock-text");
                assertNotNull(message);
                assertTrue(message.getText().contains("score"));
                letAnimationRun(2.2);
                assertNull("The notice closes itself", stage.getScene().getRoot().lookup(".schedule-lock-text"));

                Game moved = list.getItems().get(3);
                grab(list, 3);
                holdOver(list, top.getX(), top.getY());
                assertSame("No slot opens above the current game", current, list.getItems().get(0));
                assertSame(moved, list.getItems().get(1));
                assertNotNull(stage.getScene().getRoot().lookup(".schedule-lock-text"));
                release(list, top.getX(), top.getY());
                assertSame(current, schedule.getGame(0));
                assertSame(moved, schedule.getGame(1));
                assertSame(current, currentGame(controller));
                assertEquals(Integer.valueOf(3), spinner(controller, "player1Spinner").getValue());
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void playoffGamesCannotBeDraggedUntilTheirPlayersAreKnown() throws Exception
    {
        onFxThread(50, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(1);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(2);
                ListView<Game> list = node(controller, "scheduleListView");
                Pagination pages = node(controller, "roundsPagination");
                Schedule schedule = schedule(controller);
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                pages.setCurrentPageIndex(1);
                letAnimationRun(0.8);
                List<Game> semifinals = schedule.getGamesInRound(1);
                assertEquals(semifinals, list.getItems());

                grab(list, 1);
                var top = rowCenter(list, 0);
                assertNull("The game is not lifted", stage.getScene().getRoot().lookup(".schedule-drag-row"));
                var message = (Label)stage.getScene().getRoot().lookup(".schedule-lock-text");
                assertNotNull("A notice says why", message);
                assertEquals("Players not known yet", message.getText());
                release(list, top.getX(), top.getY());
                assertEquals(semifinals, schedule.getGamesInRound(1));
                letAnimationRun(2.4);
                assertNull(stage.getScene().getRoot().lookup(".schedule-lock-text"));

                pages.setCurrentPageIndex(0);
                letAnimationRun(0.8);
                Game last = list.getItems().getLast();
                grab(list, 1);
                holdOver(list, rowCenter(list, 0).getX(), rowCenter(list, 0).getY());
                release(list, rowCenter(list, 0).getX(), rowCenter(list, 0).getY());
                assertSame("Round robin games still move", last, schedule.getGame(0));

                startTournament(stage, controller);
                finishPreliminaryGames(controller);
                button(controller, "endGameButton").fire(); // Start Playoffs.
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                letAnimationRun(0.8);
                Game second = schedule.getGamesInRound(1).getLast();
                grab(list, 1);
                assertNotNull("Once the players are known, the game lifts",
                    stage.getScene().getRoot().lookup(".schedule-drag-row"));
                holdOver(list, rowCenter(list, 0).getX(), rowCenter(list, 0).getY());
                release(list, rowCenter(list, 0).getX(), rowCenter(list, 0).getY());
                assertSame(second, schedule.getGamesInRound(1).getFirst());
                assertSame(second, currentGame(controller));
            }
            finally { pressedCell = null; stage.close(); }
        });
    }
}
