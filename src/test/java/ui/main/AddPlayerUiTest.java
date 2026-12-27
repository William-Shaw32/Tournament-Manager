package ui.main;

import static org.junit.Assert.*;

import ui.dialog.AddPlayerDialog;
import ui.sound.ButtonSounds;
import ui.style.DynamicColouringUtilities;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import model.Game;
import model.Player;
import model.Schedule;
import model.ScheduleFeasibility;
import javafx.animation.PauseTransition;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TableView;
import javafx.scene.control.ListCell;
import javafx.scene.image.ImageView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Modality;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/** Opt-in live JavaFX tests: -Dtournament.uiTests=true (requires a graphical desktop). */
public class AddPlayerUiTest
{
    @BeforeClass public static void startToolkit() throws Exception
    {
        Assume.assumeTrue("Enable with -Dtournament.uiTests=true", Boolean.getBoolean("tournament.uiTests"));
        CountDownLatch started = new CountDownLatch(1);
        Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        assertTrue(started.await(10, TimeUnit.SECONDS));
    }

    @AfterClass public static void stopToolkit()
    {
        if(Boolean.getBoolean("tournament.uiTests")) Platform.exit();
    }

    private static void onFxThread(Runnable action) throws Exception
    {
        onFxThread(20, action);
    }

    private static void onFxThread(long timeoutSeconds, Runnable action) throws Exception
    {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(timeoutSeconds, TimeUnit.SECONDS);
    }

    private static void letAnimationRun(double seconds)
    {
        Object loop = new Object();
        PauseTransition pause = new PauseTransition(Duration.seconds(seconds));
        pause.setOnFinished(event -> Platform.runLater(() -> Platform.exitNestedEventLoop(loop, null)));
        pause.play();
        Platform.enterNestedEventLoop(loop);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object controller, String name)
    {
        try
        {
            Field field = controller.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T)field.get(controller);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static MainController main(Stage stage)
    {
        try
        {
            FXMLLoader loader = new FXMLLoader(AddPlayerUiTest.class.getResource("/fxml/main-view.fxml"));
            Parent root = loader.load();
            stage.setScene(new Scene(root, 1400, 900));
            stage.show();
            activeController = loader.getController();
            return activeController;
        }
        catch(Exception exception) { throw new AssertionError(exception); }
    }

    private static Button button(MainController controller, String name) { return field(controller, name); }
    private static Spinner<Integer> spinner(MainController controller, String name) { return field(controller, name); }

    private static MainController activeController;

    /** Skips the short scoreboard transition so a waiting cutscene opens right away. */
    private static void settleScoreboard()
    {
        if(activeController == null) return;
        try
        {
            Object transition = field(activeController, "scoreboardTransition");
            var finish = transition.getClass().getDeclaredMethod("finish");
            finish.setAccessible(true);
            finish.invoke(transition);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static boolean scoreboardPlaying(MainController controller)
    {
        try
        {
            Object transition = field(controller, "scoreboardTransition");
            var playing = transition.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(transition);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static Stage showingIntro(Stage owner, String rootId)
    {
        settleScoreboard();
        return openIntro(owner, rootId);
    }

    private static Stage openIntro(Stage owner, String rootId)
    {
        return Window.getWindows().stream()
            .filter(Stage.class::isInstance)
            .map(Stage.class::cast)
            .filter(window -> window.isShowing() && window.getOwner() == owner
                && window.getScene() != null && rootId.equals(window.getScene().getRoot().getId()))
            .findFirst().orElse(null);
    }

    private static void finishOpeningIntro(Stage owner)
    {
        finishCeremony(owner, "openingIntro");
    }

    private static void finishCeremony(Stage owner, String rootId)
    {
        Stage intro = showingIntro(owner, rootId);
        // A bracket-only start shows its seeds first, so the ceremony can arrive a moment later.
        for(int step = 0; step < 60 && intro == null; step++)
        {
            letAnimationRun(0.05);
            intro = openIntro(owner, rootId);
        }
        assertNotNull(intro);
        // Settle the ceremony immediately in tests of the tournament actions that follow it.
        Parent ceremony = intro.getScene().getRoot();
        try
        {
            var finish = ceremony.getClass().getDeclaredMethod("dismiss");
            finish.setAccessible(true);
            finish.invoke(ceremony);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
        assertNull(openIntro(owner, rootId));
    }

    /** Exercises the user's Continue action and waits for the window to finish closing. */
    private static void continueCeremony(Stage intro, Button continueButton)
    {
        continueButton.fire();
        if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
            assertTrue("The cutscene remains open during its closing sweep", intro.isShowing());
        for(int step = 0; step < 60 && intro.isShowing(); step++) letAnimationRun(0.05);
        assertFalse(intro.isShowing());
    }

    private static void startTournament(Stage owner, MainController controller)
    {
        button(controller, "startEndTournamentButton").fire();
        finishOpeningIntro(owner);
    }

    private static Stage skipPlayoffIntro(Stage owner, MainController controller)
    {
        Stage intro = showingIntro(owner, "playoffIntro");
        // An open bracket loads its players first, so the round animation can arrive a moment later.
        for(int step = 0; step < 40 && intro == null; step++)
        {
            letAnimationRun(0.05);
            intro = openIntro(owner, "playoffIntro");
        }
        assertNotNull(intro);
        assertEquals(Modality.WINDOW_MODAL, intro.getModality());
        assertTrue(button(controller, "endGameButton").isDisabled());
        assertTrue(spinner(controller, "player1Spinner").isDisabled());
        assertTrue(spinner(controller, "player2Spinner").isDisabled());
        Button skip = (Button)intro.getScene().lookup("#skipPlayoffIntro");
        Button proceed = (Button)intro.getScene().lookup("#continuePlayoffIntro");
        assertNotNull(skip);
        assertNotNull(proceed);
        for(int step = 0; step < 60 && skip.isDisabled(); step++) letAnimationRun(0.05);
        assertTrue(skip.isVisible() && !skip.isDisabled());
        assertTrue(!proceed.isVisible() || proceed.isDisabled());

        skip.fire();
        assertSame(intro, showingIntro(owner, "playoffIntro"));
        assertTrue(proceed.isVisible() && !proceed.isDisabled());
        assertTrue(button(controller, "endGameButton").isDisabled());
        assertTrue(spinner(controller, "player1Spinner").isDisabled());
        assertTrue(spinner(controller, "player2Spinner").isDisabled());
        return intro;
    }

    private static void continuePlayoffIntro(Stage owner, Stage intro)
    {
        continueCeremony(intro, (Button)intro.getScene().lookup("#continuePlayoffIntro"));
        assertNull(showingIntro(owner, "playoffIntro"));
    }

    private static void skipAndContinuePlayoffIntro(Stage owner, MainController controller)
    {
        Stage intro = skipPlayoffIntro(owner, controller);
        Schedule schedule = field(controller, "schedule");
        ArrayList<Player> roster = field(controller, "players");
        int qualifiers = schedule.getPlayoffPlayerCount();
        // With 2 spots, seeds 3 and 4 also appear when they play for third.
        if(qualifiers == 2 && schedule.getThirdPlaceGame() != null) qualifiers = 4;
        assertEquals(qualifiers, intro.getScene().getRoot().lookupAll(".bracket-seed-slot").size());
        for(int seed = 1; seed <= qualifiers; seed++)
        {
            Label slot = (Label)intro.getScene().lookup("#playoffSeed" + seed);
            assertNotNull("Seed " + seed + " should be visible after Skip", slot);
            assertTrue(slot.isVisible());
            assertEquals(roster.get(seed - 1).getName(), slot.getText());
        }

        continuePlayoffIntro(owner, intro);
        // Either the first playoff game is ready to score, with End Game waiting for a score that can end
        // it, or the final is next and Start Final is ready to press.
        Button endGame = button(controller, "endGameButton");
        if("End Game".equals(endGame.getText()))
        {
            assertFalse(spinner(controller, "player1Spinner").isDisabled());
            assertTrue(endGame.isDisabled());
        }
        else assertFalse(endGame.isDisabled());
    }

    private static Label bracketSlot(Stage intro, Game match, int slotIndex)
    {
        VBox card = (VBox)intro.getScene().getRoot().lookupAll(".bracket-match").stream()
            .filter(node -> node.getUserData() == match).findFirst().orElseThrow();
        return (Label)card.getChildren().get(slotIndex);
    }

    private static DialogPane activeDialog()
    {
        for(Window window : Window.getWindows())
            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane)
                return pane;
        throw new AssertionError("Expected add-player dialog");
    }

    private static void closeActiveScoreWarning()
    {
        Platform.runLater(() ->
        {
            DialogPane warning = activeDialog();
            assertNull(warning.lookup("#length-same"));
            assertEquals("Cannot add or remove player while there is an active game score", warning.getContentText());
            assertEquals(1, warning.getButtonTypes().size());
            ButtonType close = warning.getButtonTypes().getFirst();
            assertEquals("Close", close.getText());
            assertEquals(ButtonBar.ButtonData.CANCEL_CLOSE, close.getButtonData());
            ((Button)warning.lookupButton(close)).fire();
        });
    }

    private static void confirmRemoval(String option)
    {
        Platform.runLater(() ->
        {
            DialogPane pane = activeDialog();
            assertEquals("Remove Player: Adjust Games Each", pane.getHeaderText());
            ToggleButton choice = (ToggleButton)pane.lookup("#length-" + option);
            assertFalse(choice.isDisabled());
            choice.setSelected(true);
            ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
            assertEquals("Remove Player", confirm.getText());
            ((Button)pane.lookupButton(confirm)).fire();
        });
    }

    private static void answerNextDialog(ButtonBar.ButtonData data)
    {
        Platform.runLater(() ->
        {
            DialogPane pane = activeDialog();
            ButtonType answer = pane.getButtonTypes().stream().filter(b -> b.getButtonData() == data).findFirst().orElseThrow();
            ((Button)pane.lookupButton(answer)).fire();
        });
    }

    private static ListView<Game> dragSchedule(MainController controller, int players, int gamesEach)
    {
        for(int i = 0; i < players; i++) button(controller, "addPlayerButton").fire();
        spinner(controller, "gamesEachSpinner").getValueFactory().setValue(gamesEach);
        button(controller, "generateScheduleButton").fire();
        Object reveal = field(controller, "scheduleReveal");
        try
        {
            var playing = reveal.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            for(int wait = 0; wait < 120 && (boolean)playing.invoke(reveal); wait++) letAnimationRun(0.05);
            assertFalse("The reveal should finish before dragging", (boolean)playing.invoke(reveal));
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
        letAnimationRun(0.05);
        return field(controller, "scheduleListView");
    }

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
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                Schedule schedule = field(controller, "schedule");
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
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                Schedule schedule = field(controller, "schedule");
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

    @Test public void endingAGameUnloadsItThenLoadsTheNextOverTheUpdatedScoreboard() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                letAnimationRun(0.1);
                Schedule schedule = field(controller, "schedule");
                Game finished = schedule.getGame(0);
                Game next = schedule.getGame(1);
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");
                firstScore.getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();

                assertTrue("The result is saved immediately", finished.getPlayed());
                assertTrue(scoreboardPlaying(controller));
                Label firstCard = field(controller, "player1ScoreLabel");
                assertEquals("The real scoreboard is already on the next game", next.getPlayerA().getName(), firstCard.getText());
                assertEquals(Integer.valueOf(0), firstScore.getValue());
                assertEquals("The old score covers the reset field", 0, firstScore.getEditor().getOpacity(), 0.01);

                javafx.event.Event.fireEvent(firstScore, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals("Scores cannot change during the unload", Integer.valueOf(0), firstScore.getValue());

                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertEquals(1, firstScore.getEditor().getOpacity(), 0.01);
                assertFalse(firstScore.isDisabled());
                assertSame(next, field(controller, "currentGame"));
            }
            finally { stage.close(); }
        });
    }

    @Test public void gameLoadsInAfterTheOpeningCutsceneCloses() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                button(controller, "startEndTournamentButton").fire();
                Label firstCard = field(controller, "player1ScoreLabel");
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");
                assertEquals("The scoreboard stays empty during the cutscene", "", firstCard.getText());
                assertFalse(scoreboardPlaying(controller));

                finishOpeningIntro(stage);
                assertFalse("The game is on the real scoreboard", firstCard.getText().isEmpty());
                assertTrue("The load animation starts when the cutscene closes", scoreboardPlaying(controller));
                assertFalse("Scores are usable as the game loads", firstScore.isDisabled());
                javafx.event.Event.fireEvent(firstScore, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals(Integer.valueOf(1), firstScore.getValue());
                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertEquals(1, firstScore.getEditor().getOpacity(), 0.01);
            }
            finally { stage.close(); }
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
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                letAnimationRun(0.1);
                Schedule schedule = field(controller, "schedule");
                Game moved = list.getItems().get(3);
                Label firstCard = field(controller, "player1ScoreLabel");
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");

                grab(list, 3);
                var top = rowCenter(list, 0);
                holdOver(list, top.getX(), top.getY());
                assertFalse("Nothing swaps until the drop", scoreboardPlaying(controller));
                mouse(list, javafx.scene.input.MouseEvent.MOUSE_RELEASED, top.getX(), top.getY());
                pressedCell = null;

                assertSame(moved, schedule.getGame(0));
                assertSame(moved, field(controller, "currentGame"));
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

    private static Parent root(Stage stage) { return stage.getScene().getRoot(); }

    private static boolean awardPlaying(MainController controller)
    {
        try
        {
            Object award = field(controller, "standingAward");
            var playing = award.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(award);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static java.util.Map<Player, Double> standingDelays(MainController controller)
    {
        Object award = field(controller, "standingAward");
        return new java.util.IdentityHashMap<>(AddPlayerUiTest.<java.util.Map<Player, Double>>field(award, "delays"));
    }

    private static boolean reorderPlaying(MainController controller)
    {
        try
        {
            Object reorder = field(controller, "standingsReorder");
            var playing = reorder.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(reorder);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static long ghosts(Spinner<Integer> spinner)
    {
        return spinner.getParent().getChildrenUnmodifiable().stream()
            .filter(node -> node instanceof Text && !node.isManaged()).count();
    }

    @Test public void spinnerNumbersCrossfadeInTheDirectionTheyChange() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Text shown = (Text)score.getEditor().lookup(".text");

                step(score, true);
                assertEquals("The value changes immediately", Integer.valueOf(1), score.getValue());
                assertEquals("1", score.getEditor().getText());
                assertEquals("The old number drifts out", 1, ghosts(score));
                assertTrue("A rising number arrives from below", shown.getTranslateY() > 0);
                assertTrue(shown.getOpacity() < 1);

                step(score, true);
                step(score, true);
                assertEquals("Quick taps replace the change in flight", 1, ghosts(score));
                assertEquals(Integer.valueOf(3), score.getValue());
                step(score, false);
                assertTrue("A falling number arrives from above", shown.getTranslateY() < 0);

                letAnimationRun(0.3);
                assertEquals(0, ghosts(score));
                assertEquals(0, shown.getTranslateY(), 0.01);
                assertEquals(1, shown.getOpacity(), 0.01);

                score.getValueFactory().setValue(5);
                assertEquals("A value the app sets still fades", 1, ghosts(score));
                assertEquals("A value the app sets has no direction", 0, shown.getTranslateY(), 0.01);
                assertTrue(shown.getOpacity() < 1);
                letAnimationRun(0.5);

                step(score, true);
                step(score, true);
                button(controller, "endGameButton").fire();
                assertEquals("Ending a game leaves no stray numbers", 0, ghosts(score));
                assertEquals(0, shown.getTranslateY(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void gamesEachSpinsWhileFollowingTheRosterAndFadesWhenItReturns() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.5);
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                Text shown = (Text)gamesEach.getEditor().lookup(".text");
                assertEquals(Integer.valueOf(2), gamesEach.getValue());

                button(controller, "addPlayerButton").fire();
                assertEquals(Integer.valueOf(3), gamesEach.getValue());
                assertEquals("Following the roster spins", 1, ghosts(gamesEach));
                assertTrue("A rising count arrives from below", shown.getTranslateY() > 0);
                letAnimationRun(0.5);

                gamesEach.getValueFactory().setValue(1);
                letAnimationRun(0.5);
                button(controller, "addPlayerButton").fire();
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                assertEquals("Returning from a chosen value fades", 1, ghosts(gamesEach));
                assertEquals("A return has no direction", 0, shown.getTranslateY(), 0.01);
                assertTrue(shown.getOpacity() < 1);
            }
            finally { stage.close(); }
        });
    }

    @Test public void finishedGamesDisabledControlsAndFrozenStatsFadeToTheirNewLook() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);

                // A control fades as it is disabled and enabled.
                Button control = button(controller, "addPlayerButton");
                control.setDisable(false);
                letAnimationRun(0.4);
                assertEquals(1, control.getOpacity(), 0.01);
                control.setDisable(true);
                letAnimationRun(0.08);
                assertTrue("A disabled control dims gradually", control.getOpacity() < 0.99 && control.getOpacity() > 0.45);
                letAnimationRun(0.4);
                assertEquals(0.44, control.getOpacity(), 0.01);

                // A game that has just been played dims gradually in the schedule.
                ListView<?> list = field(controller, "scheduleListView");
                Object played = field(controller, "currentGame");
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                letAnimationRun(0.1);
                // The list also keeps hidden rows for measuring and reuse, which can show any game.
                ListCell<?> row = (ListCell<?>)list.lookupAll(".list-cell").stream()
                    .filter(cell -> cell instanceof ListCell<?> listed && listed.isVisible() && listed.getParent() != null
                        && listed.getParent().isVisible() && listed.getItem() == played).findFirst().orElseThrow();
                Node lettering = row.lookup(".schedule-row-content");
                assertTrue("A finished game dims gradually", lettering.getOpacity() < 0.99 && lettering.getOpacity() > 0.41);
                letAnimationRun(0.5);
                assertEquals(0.40, lettering.getOpacity(), 0.01);

                // Stats settle into their frozen look.
                TableView<Player> table = field(controller, "playersTableView");
                Text stat = (Text)table.lookupAll(".stats-column").stream()
                    .filter(node -> node instanceof javafx.scene.control.TableCell<?, ?> cell && !cell.isEmpty())
                    .map(node -> node.lookup(".text")).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
                assertEquals(1, stat.getOpacity(), 0.01);
                table.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("stats-frozen"), true);
                letAnimationRun(0.12);
                assertTrue("Frozen stats fade gradually", stat.getOpacity() < 0.99 && stat.getOpacity() > 0.56);
                letAnimationRun(0.5);
                assertEquals(0.55, stat.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void discountedGamesInTheCurrentRoundAreStruckThroughOnceTheRemovalSettles() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 6, 5);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                Game played = field(controller, "currentGame");
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                letAnimationRun(0.5);

                // Wherever the user is looking, the schedule comes back to the current round.
                Pagination pages = field(controller, "roundsPagination");
                pages.setCurrentPageIndex(2);
                letAnimationRun(0.5);
                ((TableView<Player>)field(controller, "playersTableView")).getSelectionModel().select(played.getWinner());
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ToggleButton choice = java.util.stream.Stream.of("same", "shorter", "longer")
                        .map(option -> (ToggleButton)pane.lookup("#length-" + option))
                        .filter(option -> option != null && !option.isDisabled()).findFirst().orElseThrow();
                    choice.setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "removePlayerButton").fire();

                Schedule schedule = field(controller, "schedule");
                int current = schedule.getRoundIndex(((java.util.concurrent.atomic.AtomicInteger)field(controller, "currentGameIndex")).get());
                assertEquals("The schedule returns to the current round", current, pages.getCurrentPageIndex());
                ListView<Game> list = field(controller, "scheduleListView");
                Game discounted = list.getItems().stream().filter(Game::isDiscounted).findFirst().orElseThrow();
                DiscountSweep sweep = field(controller, "discountSweep");
                assertTrue(sweep.isPlaying());
                letAnimationRun(0.05);
                assertFalse("No strike shows before the sweep reaches it", struck(list, discounted));

                // The line is drawn only once everything else has stopped moving.
                ListCell<?> row = (ListCell<?>)list.lookupAll(".list-cell").stream()
                    .filter(cell -> cell instanceof ListCell<?> shown && shown.isVisible() && shown.getParent() != null
                        && shown.getParent().isVisible() && shown.getItem() == discounted).findFirst().orElseThrow();
                javafx.scene.layout.Region line = (javafx.scene.layout.Region)row.lookup(".discount-strike");
                double widest = 0;
                boolean partway = false;
                for(int wait = 0; wait < 160 && sweep.isPlaying(); wait++)
                {
                    letAnimationRun(0.03);
                    if(line.isVisible() && line.getClip() instanceof javafx.scene.shape.Rectangle reveal)
                    {
                        assertFalse("The removal has finished first", (boolean)invoke(field(controller, "scheduleReveal"), "isPlaying"));
                        assertTrue("The line grows from the left", reveal.getWidth() >= widest);
                        widest = reveal.getWidth();
                        partway |= reveal.getWidth() > 0 && reveal.getWidth() < line.getWidth();
                    }
                }
                assertTrue("The line is drawn across the row", partway);
                assertFalse(sweep.isPlaying());
                letAnimationRun(0.1);
                assertTrue("The row keeps its line", struck(list, discounted));
                assertNull(line.getClip());
                // One line runs from the first name through the second.
                var lettering = row.lookupAll(".text").stream().filter(Node::isVisible)
                    .map(text -> text.localToScene(text.getLayoutBounds())).toList();
                var drawn = line.localToScene(line.getLayoutBounds());
                assertTrue(drawn.getMinX() < lettering.stream().mapToDouble(javafx.geometry.Bounds::getMinX).min().orElseThrow());
                assertTrue(drawn.getMaxX() > lettering.stream().mapToDouble(javafx.geometry.Bounds::getMaxX).max().orElseThrow());
                assertEquals(lettering.getFirst().getCenterY(), drawn.getCenterY(), 3);
                assertTrue("The line is thick enough to read", drawn.getHeight() >= 3);
            }
            finally { stage.close(); }
        });
    }

    /** Whether the row showing this game is struck through. */
    private static boolean struck(ListView<Game> list, Game game)
    {
        return list.lookupAll(".list-cell").stream()
            .filter(cell -> cell instanceof ListCell<?> row && row.isVisible() && row.getParent() != null
                && row.getParent().isVisible() && row.getItem() == game)
            .map(cell -> cell.lookup(".discount-strike"))
            .anyMatch(line -> line != null && line.isVisible() && line.getClip() == null);
    }

    @Test public void hidingTheScheduleFadesItOutAndShowingItFadesItBackIn() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                letAnimationRun(0.3);
                ToggleButton hide = field(controller, "hideScheduleToggle");
                Node schedule = field(controller, "rightCenterVBox");

                hide.fire();
                letAnimationRun(0.08);
                assertTrue("The schedule fades before it hides", schedule.isVisible() && schedule.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertFalse(schedule.isVisible());

                hide.fire();
                assertTrue(schedule.isVisible());
                letAnimationRun(0.08);
                assertTrue("The schedule fades back in", schedule.getOpacity() > 0.01 && schedule.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertEquals(1, schedule.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void hoverColoursTheTableTheThirdPlaceBoxAndEditModeEaseIn() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                letAnimationRun(0.2);

                // The players table fades in with the first player.
                TableView<Player> table = field(controller, "playersTableView");
                assertFalse(table.isVisible());
                double[] faintest = {1};
                table.opacityProperty().addListener((property, was, now) -> faintest[0] = Math.min(faintest[0], now.doubleValue()));
                button(controller, "addPlayerButton").fire();
                assertTrue(table.isVisible());
                letAnimationRun(0.4);
                assertTrue("The table fades in", faintest[0] < 0.5);
                assertEquals(1, table.getOpacity(), 0.01);

                // A hovered button eases to its hover colour.
                Button add = button(controller, "addPlayerButton");
                Object resting = add.getBackground().getFills().getFirst().getFill();
                add.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), true);
                letAnimationRun(0.06);
                Object partway = add.getBackground().getFills().getFirst().getFill();
                letAnimationRun(0.3);
                Object hovered = add.getBackground().getFills().getFirst().getFill();
                assertNotEquals("Hovering changes the colour", resting, hovered);
                assertNotEquals("The hover colour eases in", hovered, partway);
                assertNotEquals(resting, partway);
                add.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), false);

                // The 3rd place option fades in once four players advance.
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                CheckBox thirdPlace = field(controller, "thirdPlaceGameCheckBox");
                Spinner<Integer> advancing = spinner(controller, "playersAdvancingSpinner");
                advancing.getValueFactory().setValue(3);
                letAnimationRun(0.4);
                assertFalse(thirdPlace.isVisible());
                advancing.getValueFactory().setValue(4);
                letAnimationRun(0.08);
                assertTrue("The 3rd place option fades in", thirdPlace.isVisible()
                    && thirdPlace.getOpacity() > 0.01 && thirdPlace.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertEquals(1, thirdPlace.getOpacity(), 0.01);
                advancing.getValueFactory().setValue(3);
                letAnimationRun(0.08);
                assertTrue("The 3rd place option fades out", thirdPlace.isVisible() && thirdPlace.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertFalse(thirdPlace.isVisible());

                // The gold edit border eases in.
                ListView<Game> list = dragSchedule(controller, 5, 4);
                letAnimationRun(0.3);
                Object plain = list.getBorder().getStrokes().getFirst().getTopStroke();
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                letAnimationRun(0.08);
                Object easing = list.getBorder().getStrokes().getFirst().getTopStroke();
                letAnimationRun(0.4);
                Object gold = list.getBorder().getStrokes().getFirst().getTopStroke();
                assertNotEquals("Edit mode changes the border", plain, gold);
                assertNotEquals("The edit border eases in", gold, easing);
                assertNotEquals(plain, easing);
            }
            finally { stage.close(); }
        });
    }

    @Test public void pageMarkerSlidesToTheNewRound() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 9);
                letAnimationRun(0.3);
                Pagination pages = field(controller, "roundsPagination");
                Object marker = field(controller, "pageMarker");
                Node first = pages.lookupAll(".number-button").stream()
                    .filter(node -> "1".equals(((ToggleButton)node).getText())).findFirst().orElseThrow();
                Node third = pages.lookupAll(".number-button").stream()
                    .filter(node -> "3".equals(((ToggleButton)node).getText())).findFirst().orElseThrow();
                double from = first.localToScene(first.getLayoutBounds()).getMinX();
                double to = third.localToScene(third.getLayoutBounds()).getMinX();

                pages.setCurrentPageIndex(2);
                letAnimationRun(0.1);
                assertTrue((boolean)invoke(marker, "isPlaying"));
                assertTrue("The new page looks plain until the marker arrives",
                    pages.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("marker-moving")));
                javafx.scene.shape.Rectangle window = field(marker, "window");
                double partway = stage.getScene().getRoot().localToScene(window.getX(), 0).getX();
                assertTrue("The marker is on its way", partway > from + 1 && partway < to - 1);
                letAnimationRun(0.4);
                assertFalse((boolean)invoke(marker, "isPlaying"));
                assertFalse(pages.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("marker-moving")));
                assertTrue(((javafx.scene.Group)field(marker, "overlay")).getChildren().isEmpty());

                // Every later change slides too, including one that turns round partway.
                pages.setCurrentPageIndex(0);
                letAnimationRun(0.1);
                assertTrue((boolean)invoke(marker, "isPlaying"));
                pages.setCurrentPageIndex(1);
                letAnimationRun(0.1);
                assertTrue((boolean)invoke(marker, "isPlaying"));
                letAnimationRun(0.4);
                assertFalse((boolean)invoke(marker, "isPlaying"));
                pages.setCurrentPageIndex(2);
                letAnimationRun(0.1);
                assertTrue("A third slide still plays", (boolean)invoke(marker, "isPlaying"));
                letAnimationRun(0.4);
                assertTrue(((javafx.scene.Group)field(marker, "overlay")).getChildren().isEmpty());
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void gamesEachStepsOverOddLengthsForAnOddRoster() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                assertEquals(Integer.valueOf(2), gamesEach.getValue());

                // Three players can only each play an even number of games.
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(6), gamesEach.getValue());
                step(gamesEach, false);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                Text shown = (Text)gamesEach.getEditor().lookup(".text");
                assertTrue("A step down still spins downward", shown.getTranslateY() < 0);
                letAnimationRun(0.3);

                // An even roster steps one at a time again.
                button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                assertEquals(Integer.valueOf(3), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());

                // Back to an odd roster, and an even length generates with no warning.
                ((TableView<Player>)field(controller, "playersTableView")).getSelectionModel().selectFirst();
                button(controller, "removePlayerButton").fire();
                letAnimationRun(0.4);
                assertEquals(Integer.valueOf(2), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                button(controller, "generateScheduleButton").fire();
                assertFalse("The schedule is generated", ((Schedule)field(controller, "schedule")).isEmpty());
            }
            finally { stage.close(); }
        });
    }

    @Test public void endingAGameLeavesFocusOnTheScoresNotTheScoreToWin() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                javafx.scene.control.TextField target = field(controller, "scoreToWinTextField");
                target.setText("");
                Button endGame = button(controller, "endGameButton");
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                assertFalse(endGame.isDisabled());
                endGame.requestFocus();
                assertTrue(endGame.isFocused());
                endGame.fire();
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                letAnimationRun(0.3);
                assertTrue("End Game waits for the next score", endGame.isDisabled());
                assertFalse("The empty score to win is not singled out", target.isFocused());
            }
            finally { stage.close(); }
        });
    }

    @Test public void generatingKeepsFocusOffTheGameLog() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                Button generate = button(controller, "generateScheduleButton");
                Node gameLog = field(controller, "viewGameHistoryButton");
                generate.requestFocus();
                generate.fire();
                letAnimationRun(0.1);
                assertTrue("Generate waits for the reveal", generate.isDisabled());
                assertFalse("The game log is not singled out", gameLog.isFocused());
                Object reveal = field(controller, "scheduleReveal");
                for(int wait = 0; wait < 80 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                letAnimationRun(0.1);
                assertFalse(generate.isDisabled());
                assertFalse(gameLog.isFocused());
            }
            finally { stage.close(); }
        });
    }

    @Test public void holdingAScoreUpStopsAtTheScoreToWinOnce() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                ((javafx.scene.control.TextField)field(controller, "scoreToWinTextField")).setText("11");
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Node up = score.lookup(".increment-arrow-button");

                // Holding from below stops on the score to win.
                pressArrow(up);
                letAnimationRun(2);
                releaseArrow(up);
                assertEquals("A hold from below stops at the score to win", Integer.valueOf(11), score.getValue());

                // Holding again from there keeps going.
                pressArrow(up);
                letAnimationRun(0.8);
                releaseArrow(up);
                assertTrue("A second hold goes past it", score.getValue() > 12);

                // Single clicks are not affected.
                score.getValueFactory().setValue(10);
                step(score, true);
                step(score, true);
                assertEquals(Integer.valueOf(12), score.getValue());

                // Holding the Up key stops the same way.
                score.getValueFactory().setValue(8);
                score.requestFocus();
                for(int repeat = 0; repeat < 8; repeat++)
                    javafx.event.Event.fireEvent(score, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                        "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                javafx.event.Event.fireEvent(score, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_RELEASED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals("A held Up key stops at the score to win", Integer.valueOf(11), score.getValue());
            }
            finally { stage.close(); }
        });
    }

    private static void pressArrow(Node arrow)
    {
        javafx.event.Event.fireEvent(arrow, new MouseEvent(MouseEvent.MOUSE_PRESSED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null));
    }

    private static void releaseArrow(Node arrow)
    {
        javafx.event.Event.fireEvent(arrow, new MouseEvent(MouseEvent.MOUSE_RELEASED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
            false, false, false, false, false, false, false, false, false, true, null));
    }

    /** Presses and releases one of the spinner's arrows the way the user would. */
    private static void step(Spinner<?> spinner, boolean up)
    {
        Node arrow = spinner.lookup(up ? ".increment-arrow-button" : ".decrement-arrow-button");
        assertNotNull(arrow);
        for(javafx.event.EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED))
            javafx.event.Event.fireEvent(arrow, new MouseEvent(type, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null));
    }

    /** The vertical start of a changing number: 0 for a crossfade, nonzero for a spin. */
    private static double incomingDrift(Object motion, Text shown)
    {
        java.util.Map<Text, ?> changes = field(motion, "changes");
        Object change = changes.get(shown);
        assertNotNull("The number should be animating", change);
        Text incoming = field(change, "incoming");
        return incoming.getTranslateY();
    }

    @Test public void onlyGameResultsSpinWhileSetupAndRecountsCrossfade() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                Object motion = field(controller, "textMotion");
                Label remaining = field(controller, "numGamesRemainingLabel");
                letAnimationRun(0.3);

                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                assertEquals("4", remaining.getText());
                letAnimationRun(0.03);
                assertEquals("Setting up a new count crossfades", 0, incomingDrift(motion, textOf(remaining)), 0.01);
                letAnimationRun(1.5);

                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                letAnimationRun(0.03);
                assertTrue("A finished game spins the count down", incomingDrift(motion, textOf(remaining)) < 0);
                letAnimationRun(0.5);

                // A tied score would block the end of a game, so the next step recounts the table instead.
                TableView<Player> table = field(controller, "playersTableView");
                Player player = table.getItems().getFirst();
                player.clearStats();
                table.refresh();
                letAnimationRun(0.03);
                java.util.Map<Text, ?> changes = field(motion, "changes");
                assertFalse("Recounted stats animate", changes.isEmpty());
                for(var entry : changes.entrySet())
                {
                    Text incoming = field(entry.getValue(), "incoming");
                    if(incoming != null) assertEquals("A recount crossfades", 0, incoming.getTranslateY(), 0.01);
                }
            }
            finally { stage.close(); }
        });
    }

    @Test public void updatedStatsAndRemainingGamesSpinToTheirNewNumbers() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.2);
                Object motion = field(controller, "textMotion");
                java.util.Map<?, ?> spins = field(motion, "changes");
                Label remaining = field(controller, "numGamesRemainingLabel");
                String before = remaining.getText();

                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertEquals("The count changes immediately", Integer.toString(Integer.parseInt(before) - 1), remaining.getText());
                letAnimationRun(0.05);
                // The remaining count plus each player's games played and the winner's wins.
                assertTrue("Numbers spin to their new values", spins.size() >= 3);
                assertTrue(remaining.getChildrenUnmodifiable().stream()
                    .anyMatch(node -> node instanceof Text text && text.getClip() != null));

                // The ratio column crossfades, which runs a little longer than a spin.
                letAnimationRun(0.5);
                assertTrue("Every spin finishes", spins.isEmpty());
                assertTrue(remaining.getChildrenUnmodifiable().stream()
                    .noneMatch(node -> node instanceof Text text && text.getClip() instanceof javafx.scene.shape.Rectangle clip
                        && clip.getWidth() == 0));
            }
            finally { stage.close(); }
        });
    }

    private static Text textOf(javafx.scene.control.Labeled labeled)
    {
        return (Text)labeled.getChildrenUnmodifiable().stream().filter(Text.class::isInstance).reduce((a, b) -> b).orElseThrow();
    }

    @Test public void roundTitleSlidesWithThePageAndButtonsCrossfadeTheirWording() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                Button generate = button(controller, "generateScheduleButton");
                dragSchedule(controller, 5, 4);
                letAnimationRun(0.05);
                Object motion = field(controller, "textMotion");
                java.util.Map<Text, ?> changes = field(motion, "changes");
                assertEquals("Regenerate", generate.getText());
                letAnimationRun(0.3);

                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(8);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1.5);
                Label title = field(controller, "roundTitleLabel");
                Pagination pages = field(controller, "roundsPagination");
                assertTrue(pages.getPageCount() > 1);
                pages.setCurrentPageIndex(1);
                assertEquals("The title changes immediately", "Round Robin 2", title.getText());
                letAnimationRun(0.05);
                assertTrue("The title slides", changes.containsKey(textOf(title)));
                var change = changes.get(textOf(title));
                Text outgoing = field(change, "outgoing");
                letAnimationRun(0.06);
                assertTrue("Paging forward moves the old title to the left", outgoing.getTranslateX() < 0);
                letAnimationRun(0.5);
                assertTrue(changes.isEmpty());

                button(controller, "startEndTournamentButton").fire();
                assertEquals("End Tournament", button(controller, "startEndTournamentButton").getText());
                letAnimationRun(0.05);
                assertTrue("Button wording crossfades", changes.containsKey(textOf(button(controller, "startEndTournamentButton"))));
                finishOpeningIntro(stage);
            }
            finally { stage.close(); }
        });
    }

    @Test public void changingRoundsSlidesTheScheduleTheWayThePageMoved() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                ListView<Game> list = dragSchedule(controller, 4, 9);
                Schedule schedule = field(controller, "schedule");
                Object slide = field(controller, "scheduleSlide");
                Pagination pages = field(controller, "roundsPagination");
                assertFalse("A new schedule uses its own reveal", (boolean)invoke(slide, "isPlaying"));

                pages.setCurrentPageIndex(1);
                assertEquals("The new round is in the list at once", schedule.getGamesInRound(1), list.getItems());
                assertTrue((boolean)invoke(slide, "isPlaying"));
                letAnimationRun(0.08);
                assertTrue("Moving forward brings the new games in from the right",
                    list.lookupAll(".list-cell").stream().anyMatch(cell -> cell instanceof ListCell<?> row
                        && row.getGraphic() != null && row.getGraphic().getTranslateX() > 1));
                letAnimationRun(0.35);
                assertFalse((boolean)invoke(slide, "isPlaying"));
                for(var cell : list.lookupAll(".list-cell"))
                    if(cell instanceof ListCell<?> row && row.getGraphic() != null)
                    {
                        assertEquals(0, row.getGraphic().getTranslateX(), 0.01);
                        assertEquals(1, row.getGraphic().getOpacity(), 0.01);
                    }

                pages.setCurrentPageIndex(0);
                letAnimationRun(0.08);
                assertTrue("Moving back brings the games in from the left",
                    list.lookupAll(".list-cell").stream().anyMatch(cell -> cell instanceof ListCell<?> row
                        && row.getGraphic() != null && row.getGraphic().getTranslateX() < -1));
                letAnimationRun(0.35);
            }
            finally { stage.close(); }
        });
    }

    private static Object invoke(Object target, String method)
    {
        try
        {
            var call = target.getClass().getDeclaredMethod(method);
            call.setAccessible(true);
            return call.invoke(target);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    @SuppressWarnings("unchecked")
    @Test public void renamedPlayerCrossfadesInTheScheduleAndScoreboard() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.2);
                Object motion = field(controller, "textMotion");
                java.util.Map<?, ?> changes = field(motion, "changes");
                TableView<Player> table = field(controller, "playersTableView");
                Player renamed = field(controller, "playerA");
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, table.getItems().indexOf(renamed), nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                try
                {
                    var handler = MainController.class.getDeclaredMethod("onNameEditCommit", javafx.scene.control.TableColumn.CellEditEvent.class);
                    handler.setAccessible(true);
                    handler.invoke(controller, commit);
                }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }

                assertEquals("Nova", renamed.getName());
                assertEquals("Nova", ((Label)field(controller, "player1ScoreLabel")).getText());
                letAnimationRun(0.05);
                // The scoreboard card and every schedule entry with the player crossfade to the new name.
                assertTrue(changes.size() >= 2);
                letAnimationRun(0.5);
                assertTrue(changes.isEmpty());
            }
            finally { stage.close(); }
        });
    }

    @Test public void playersSlideToTheirNewStandingsWithoutChangingTheTableHeight() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 5, 4);
                startTournament(stage, controller);
                settleScoreboard();
                TableView<Player> table = field(controller, "playersTableView");
                ArrayList<Player> standings = field(controller, "players");
                Schedule schedule = field(controller, "schedule");
                boolean sawMove = false;
                while(!sawMove && schedule.getNumGamesRemaining() > 1)
                {
                    var before = new ArrayList<>(table.getItems());
                    double height = table.getHeight();
                    // The second player wins so the winner usually starts lower in the table.
                    spinner(controller, "player2Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    assertEquals("The table holds its final order at once", standings, table.getItems());
                    if(before.equals(table.getItems()))
                    {
                        assertFalse("Nothing moves when the order holds", reorderPlaying(controller));
                        settleScoreboard();
                        continue;
                    }
                    sawMove = true;
                    assertTrue(reorderPlaying(controller));
                    letAnimationRun(0.5);
                    assertTrue("Rows are drawn away from their final places mid-move",
                        table.lookupAll(".table-row-cell").stream().anyMatch(row -> Math.abs(row.getTranslateY()) > 1));
                    assertEquals("The table keeps its height", height, table.getHeight(), 0.5);
                    for(int wait = 0; wait < 40 && reorderPlaying(controller); wait++) letAnimationRun(0.05);
                    assertFalse(reorderPlaying(controller));
                    for(var row : table.lookupAll(".table-row-cell"))
                    {
                        assertEquals(0, row.getTranslateY(), 0.01);
                        assertNull(row.getClip());
                    }
                    assertNull(stage.getScene().getRoot().lookup(".table-row-cell .floating"));
                }
                assertTrue("A game should change the standings", sawMove);
            }
            finally { stage.close(); }
        });
    }

    @Test public void roundRobinFinishClimbsFromEliminationsIntoTrophies() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 6, 5);
                startTournament(stage, controller);
                settleScoreboard();
                Schedule schedule = field(controller, "schedule");
                while(schedule.getNumGamesRemaining() > 0)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    if(schedule.getNumGamesRemaining() > 0) settleScoreboard();
                }
                // A round robin with no playoffs waits for Award Victors before handing out places.
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                ArrayList<Player> standings = field(controller, "players");
                var startTimes = standingDelays(controller);
                assertEquals(6, startTimes.size());
                for(int row = 0; row < 6; row++)
                    assertEquals("Rows start 70ms apart from the bottom up", (5 - row) * 70.0, startTimes.get(standings.get(row)), 0.01);
                assertEquals(3, standings.get(2).getPlacement());
                assertEquals(1, standings.get(0).getPlacement());
                assertEquals(0, standings.get(3).getPlacement());

                letAnimationRun(1.0);
                assertNull("The podium waits for the top of the climb", openIntro(stage, "podiumIntro"));
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertNotNull(openIntro(stage, "podiumIntro"));
                assertFalse(awardPlaying(controller));
                finishCeremony(stage, "podiumIntro");
            }
            finally { stage.close(); }
        });
    }

    @Test public void nonQualifiersDrainBottomUpBeforeThePlayoffsOpen() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(4);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(0.2);
                startTournament(stage, controller);
                settleScoreboard();
                Schedule schedule = field(controller, "schedule");
                Button endGame = button(controller, "endGameButton");
                while(!"Start Playoffs".equals(endGame.getText()))
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    endGame.fire();
                    settleScoreboard();
                }
                endGame.fire();
                assertTrue(schedule.playoffsStarted());
                ArrayList<Player> standings = field(controller, "players");
                var startTimes = standingDelays(controller);
                assertEquals(3, startTimes.size());
                assertEquals(0, startTimes.get(standings.get(4)), 0.01);
                assertEquals(70, startTimes.get(standings.get(3)), 0.01);
                assertEquals(140, startTimes.get(standings.get(2)), 0.01);
                assertTrue(standings.get(4).isEliminated());
                assertNull("The playoffs wait for the colour to drain", openIntro(stage, "playoffIntro"));
                for(int wait = 0; wait < 60 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                Stage intro = openIntro(stage, "playoffIntro");
                assertNotNull(intro);
                assertFalse(awardPlaying(controller));
                intro.close();
            }
            finally { stage.close(); }
        });
    }

    @Test public void standingsAwardPlaysBeforeThePodiumOpens() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 3, 2);
                startTournament(stage, controller);
                settleScoreboard();
                Schedule schedule = field(controller, "schedule");
                TableView<Player> table = field(controller, "playersTableView");
                ArrayList<Player> roster = field(controller, "players");
                while(schedule.getNumGamesRemaining() > 0)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    if(schedule.getNumGamesRemaining() > 0) settleScoreboard();
                }
                assertTrue("No places are awarded before Award Victors", roster.stream().allMatch(player -> player.getPlacement() == 0));
                letAnimationRun(0.05);
                assertTrue("No trophies show before Award Victors", table.lookupAll(".placement-trophy").stream()
                    .noneMatch(node -> node.getScene() != null && node.isVisible()));
                // A round robin with no playoffs waits for Award Victors before handing out places.
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                for(int place = 1; place <= 3; place++)
                {
                    final int expected = place;
                    assertEquals("Placements are saved immediately", 1,
                        roster.stream().filter(player -> player.getPlacement() == expected).count());
                }
                // Pressing Award Victors starts the climb straight away, rather than after a finished game's flare.
                assertTrue(awardPlaying(controller));
                assertNull("The podium waits for the award", openIntro(stage, "podiumIntro"));

                letAnimationRun(0.75);
                assertNull("The podium is still waiting as the trophies land", openIntro(stage, "podiumIntro"));
                for(int wait = 0; wait < 60 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertFalse("The award has finished", awardPlaying(controller));
                assertNotNull("The podium opens after the award", openIntro(stage, "podiumIntro"));
                root(stage).applyCss();
                root(stage).layout();
                assertEquals(3, table.lookupAll(".placement-trophy").stream()
                    .filter(node -> node.getScene() != null && node.isVisible()).count());
                finishCeremony(stage, "podiumIntro");
            }
            finally { stage.close(); }
        });
    }

    @Test public void finalGameUnloadsBeforeThePodiumOpens() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 3, 2);
                startTournament(stage, controller);
                letAnimationRun(0.1);
                Schedule schedule = field(controller, "schedule");
                while(schedule.getNumGamesRemaining() > 1)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    settleScoreboard();
                }
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertTrue(scoreboardPlaying(controller));
                assertNull("The podium waits for the old game to leave", openIntro(stage, "podiumIntro"));
                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertNull("Without playoffs, the podium waits for Award Victors", openIntro(stage, "podiumIntro"));
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                Stage podium = null;
                for(int wait = 0; wait < 80 && podium == null; wait++)
                {
                    letAnimationRun(0.05);
                    podium = openIntro(stage, "podiumIntro");
                }
                assertNotNull(podium);
                Button continueButton = (Button)podium.getScene().lookup("#continuePodiumIntro");
                assertNotNull(continueButton);
                for(int step = 0; step < 40 && !continueButton.isVisible(); step++) letAnimationRun(0.25);
                assertTrue(continueButton.isVisible());
                continueCeremony(podium, continueButton);
            }
            finally { stage.close(); }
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
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                Schedule schedule = field(controller, "schedule");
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
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
                Schedule schedule = field(controller, "schedule");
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
                assertSame(current, field(controller, "currentGame"));
                assertEquals(Integer.valueOf(3), spinner(controller, "player1Spinner").getValue());
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    @Test public void scoreToWinBlocksEarlyFinishAndAllowsExactOrHigherScores() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                ((javafx.scene.control.TextField)field(controller, "scoreToWinTextField")).setText("11");
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                Schedule schedule = field(controller, "schedule");
                Button endGame = button(controller, "endGameButton");
                // Below the score to win, or tied, End Game stays disabled rather than warning.
                for(int[] scores : new int[][] {{10, 9}, {9, 10}, {12, 12}, {0, 0}})
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(scores[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(scores[1]);
                    Game current = field(controller, "currentGame");
                    assertTrue("End Game is disabled at " + scores[0] + "-" + scores[1], endGame.isDisabled());
                    endGame.fire();
                    assertSame(current, field(controller, "currentGame"));
                    assertFalse(current.getPlayed());
                    assertEquals(0, current.getPlayerA().getGamesPlayed());
                    assertEquals(0, current.getPlayerB().getGamesPlayed());
                    assertEquals(4, schedule.getNumGamesRemaining());
                }
                // Lowering the target mid-game can make the current score enough.
                spinner(controller, "player1Spinner").getValueFactory().setValue(7);
                spinner(controller, "player2Spinner").getValueFactory().setValue(5);
                assertTrue(endGame.isDisabled());
                ((javafx.scene.control.TextField)field(controller, "scoreToWinTextField")).setText("7");
                assertFalse("A lower target enables End Game", endGame.isDisabled());
                ((javafx.scene.control.TextField)field(controller, "scoreToWinTextField")).setText("11");
                assertTrue(endGame.isDisabled());
                for(int[] scores : new int[][] {{11, 9}, {8, 12}})
                {
                    Game current = field(controller, "currentGame");
                    spinner(controller, "player1Spinner").getValueFactory().setValue(scores[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(scores[1]);
                    assertFalse("A winning score enables End Game", endGame.isDisabled());
                    endGame.fire();
                    assertTrue(current.getPlayed());
                    assertEquals(Integer.valueOf(scores[0]), current.getScoreA());
                    assertEquals(Integer.valueOf(scores[1]), current.getScoreB());
                }
                assertEquals(2, schedule.getNumGamesRemaining());
            }
            finally { stage.close(); }
        });
    }

    private static void adjustGamesEach(MainController controller, String option)
    {
        button(controller, "generateScheduleButton").fire();
        Platform.runLater(() ->
        {
            DialogPane pane = activeDialog();
            assertEquals("Adjust Games Each", pane.getHeaderText());
            ToggleButton choice = (ToggleButton)pane.lookup("#length-" + option);
            assertFalse(choice.isDisabled());
            choice.setSelected(true);
            ButtonType select = pane.getButtonTypes().stream().filter(b -> b.getButtonData()
                == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow();
            ((Button)pane.lookupButton(select)).fire();
        });
        javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
            javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
        button(controller, "generateScheduleButton").fire();
    }

    @Test public void sameGamesEachIsPendingUntilScheduleAndBracketAreConfirmedTogether() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                Schedule previous = field(controller, "schedule");
                Game result = previous.getGame(0);
                Game upcoming = field(controller, "currentGame");
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
                    ButtonType select = pane.getButtonTypes().stream().filter(b -> b.getButtonData()
                        == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(select)).fire();
                });
                javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
                assertSame(previous, field(controller, "schedule"));
                assertSame(upcoming, field(controller, "currentGame"));
                assertEquals(4, previous.getPlayoffPlayerCount());
                assertEquals("Confirm", button(controller, "generateScheduleButton").getText());
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                button(controller, "generateScheduleButton").fire();
                Schedule rebuilt = field(controller, "schedule");
                assertNotSame(previous, rebuilt);
                assertSame(result, rebuilt.getGame(0));
                assertNotSame(upcoming, field(controller, "currentGame"));
                assertNotSame(previous.getChampionshipGame(), rebuilt.getChampionshipGame());
                assertEquals(Integer.valueOf(2), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(2), spinner(controller, "playersAdvancingSpinner").getValue());
                assertEquals(2, rebuilt.getPlayoffPlayerCount());
                assertEquals("Modify", button(controller, "generateScheduleButton").getText());
                assertFalse(spinner(controller, "player1Spinner").isDisabled());
                assertEquals(1, result.getWinner().getWins());
            }
            finally { stage.close(); }
        });
    }

    @Test public void confirmedEditPopsBeforeTheRebuiltScheduleAppears() throws Exception
    {
        javax.sound.sampled.AudioFormat format = new javax.sound.sampled.AudioFormat(44_100, 16, 2, true, false);
        org.junit.Assume.assumeTrue("Needs an audio output", javax.sound.sampled.AudioSystem.isLineSupported(
            new javax.sound.sampled.DataLine.Info(javax.sound.sampled.SourceDataLine.class, format)));
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            ButtonSounds sounds = new ButtonSounds();
            try
            {
                MainController controller = main(stage);
                sounds.install();
                letAnimationRun(0.5);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                letAnimationRun(1.2);

                // Confirming with nothing changed stays quiet and leaves the schedule alone.
                Object reveal = field(controller, "scheduleReveal");
                button(controller, "generateScheduleButton").fire();
                button(controller, "generateScheduleButton").fire();
                assertNull(field(reveal, "held"));

                // A real change pops first, and the rebuilt games wait hidden until the pop has finished.
                button(controller, "generateScheduleButton").fire();
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
                    ButtonType select = pane.getButtonTypes().stream().filter(b -> b.getButtonData()
                        == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(select)).fire();
                });
                javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
                letAnimationRun(1.2);
                button(controller, "generateScheduleButton").fire();
                assertTrue("The rebuilt schedule reveals", (boolean)invoke(reveal, "isPlaying"));
                assertNotNull("It waits for the pop", field(reveal, "held"));
                letAnimationRun(0.15);
                assertNotNull("Still waiting partway through the pop", field(reveal, "held"));
                for(int wait = 0; wait < 60 && field(reveal, "held") != null; wait++) letAnimationRun(0.05);
                assertNull("The reveal begins once the pop ends", field(reveal, "held"));
                for(int wait = 0; wait < 60 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                assertFalse((boolean)invoke(reveal, "isPlaying"));
            }
            finally
            {
                sounds.close();
                stage.close();
            }
        });
    }

    @Test public void livePlayoffEditsReturnToTheCurrentOrLastRoundRobin() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(6);
                Spinner<Integer> advancing = spinner(controller, "playersAdvancingSpinner");
                advancing.getValueFactory().setValue(4);
                Button edit = button(controller, "generateScheduleButton");
                edit.fire();
                startTournament(stage, controller);
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                for(int i = 0; i < 7; i++)
                {
                    score.getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }

                Pagination pages = field(controller, "roundsPagination");
                ListView<Game> list = field(controller, "scheduleListView");
                Schedule schedule = field(controller, "schedule");
                Game current = field(controller, "currentGame");
                score.getValueFactory().setValue(3);
                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                assertTrue(list.getItems().getFirst().isPlayoff());

                edit.fire();
                advancing.getValueFactory().setValue(2);
                ArrayList<Game> displayedOnConfirm = new ArrayList<>();
                ListChangeListener<Game> trackDisplayedRound = change -> displayedOnConfirm.addAll(list.getItems());
                list.getItems().addListener(trackDisplayedRound);
                try { edit.fire(); }
                finally { list.getItems().removeListener(trackDisplayedRound); }
                assertFalse(displayedOnConfirm.stream().anyMatch(Game::isPlayoff));
                assertEquals(1, pages.getCurrentPageIndex());
                assertEquals(schedule.getGamesInRound(1), list.getItems());
                assertEquals(2, schedule.getPlayoffPlayerCount());
                assertSame(current, field(controller, "currentGame"));
                assertEquals(Integer.valueOf(3), score.getValue());
                assertFalse(pages.isDisabled());

                finishPreliminaryGames(controller);
                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                edit.fire();
                advancing.getValueFactory().setValue(4);
                CheckBox thirdPlace = field(controller, "thirdPlaceGameCheckBox");
                thirdPlace.setSelected(true);
                edit.fire();
                assertEquals(1, pages.getCurrentPageIndex());
                assertNotNull(schedule.getThirdPlaceGame());
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());

                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                assertTrue(list.getItems().contains(schedule.getThirdPlaceGame()));
                Game finalGame = schedule.getChampionshipGame();
                edit.fire();
                thirdPlace.setSelected(false);
                edit.fire();
                assertEquals(1, pages.getCurrentPageIndex());
                assertEquals(schedule.getGamesInRound(1), list.getItems());
                assertTrue(list.getItems().stream().allMatch(Game::getPlayed));
                assertFalse(pages.isDisabled());
                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                assertEquals(1, list.getItems().size());
                assertSame(finalGame, list.getItems().getFirst());
            }
            finally { stage.close(); }
        });
    }

    @Test public void liveRebuildRevealsOnlyUnfinishedGamesInTheCurrentRound() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                stage.setHeight(720);
                for(int i = 0; i < 6; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(15);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                for(int game = 0; game < 28; game++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                Schedule previous = field(controller, "schedule");
                Game lastResult = previous.getGame(27);
                Pagination pages = field(controller, "roundsPagination");
                pages.setCurrentPageIndex(2);

                adjustGamesEach(controller, "same");
                Schedule rebuilt = field(controller, "schedule");
                assertNotSame(previous, rebuilt);
                assertSame(lastResult, rebuilt.getGame(27));
                assertSame(rebuilt.getGame(28), field(controller, "currentGame"));
                assertEquals(1, pages.getCurrentPageIndex());
                assertTrue(pages.isDisabled());

                ListView<Game> list = field(controller, "scheduleListView");
                FutureTask<Void> verifyVisibleRows = new FutureTask<>(() ->
                {
                    var flow = (VirtualFlow<?>)list.lookup(".virtual-flow");
                    var completed = (ListCell<?>)flow.getVisibleCell(12);
                    var firstPending = (ListCell<?>)flow.getVisibleCell(13);
                    var lastPending = (ListCell<?>)flow.getVisibleCell(14);
                    assertNotNull(completed);
                    assertNotNull(firstPending);
                    assertNotNull(lastPending);
                    assertSame(lastResult, completed.getItem());
                    // A played game dims its lettering, leaving room for a bright discount line above it.
                    assertEquals(0.40, completed.lookup(".schedule-row-content").getOpacity(), 0.0);
                    assertEquals(1.0, completed.getGraphic().getOpacity(), 0.0);
                    assertEquals(0.0, firstPending.getGraphic().getOpacity(), 0.0);
                    assertEquals(0.0, lastPending.getGraphic().getOpacity(), 0.0);
                    return null;
                });
                stage.getScene().addPostLayoutPulseListener(verifyVisibleRows);
                try
                {
                    letAnimationRun(0.1);
                    assertTrue("The rebuilt round was laid out", verifyVisibleRows.isDone());
                    verifyVisibleRows.get();
                }
                catch(Exception exception) { throw new AssertionError(exception); }
                finally { stage.getScene().removePostLayoutPulseListener(verifyVisibleRows); }
            }
            finally { stage.close(); }
        });
    }

    @Test public void reducingGamesEachCanFinishPreliminariesOrTournamentImmediately() throws Exception
    {
        onFxThread(() ->
        {
            for(int advancing : new int[] {0, 2})
            {
                Stage stage = new Stage();
                try
                {
                    MainController controller = main(stage);
                    for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                    spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                    spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(advancing);
                    button(controller, "generateScheduleButton").fire();
                    startTournament(stage, controller);
                    for(int i = 0; i < 2; i++)
                    {
                        spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                        button(controller, "endGameButton").fire();
                    }
                    adjustGamesEach(controller, "shorter");
                    Schedule reduced = field(controller, "schedule");
                    assertEquals(Integer.valueOf(1), spinner(controller, "gamesEachSpinner").getValue());
                    assertEquals("Modify", button(controller, "generateScheduleButton").getText());
                    if(advancing == 0)
                    {
                        assertEquals(0, reduced.getNumGamesRemaining());
                        assertNull(field(controller, "currentGame"));
                        // Finishing by an edit waits for Award Victors, just like the last game does.
                        assertFalse(button(controller, "addPlayerButton").isDisabled());
                        assertTrue("The game unloads", (boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying"));
                        assertEquals("Award Victors", button(controller, "endGameButton").getText());
                        button(controller, "endGameButton").fire();
                        assertTrue("The medals animate", (boolean)invoke(field(controller, "standingAward"), "isPlaying"));
                        assertTrue(button(controller, "addPlayerButton").isDisabled());
                        finishCeremony(stage, "podiumIntro");
                    }
                    else
                    {
                        assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                        assertFalse(reduced.playoffsStarted());
                        adjustGamesEach(controller, "longer");
                        assertEquals(Integer.valueOf(2), spinner(controller, "gamesEachSpinner").getValue());
                        assertEquals("End Game", button(controller, "endGameButton").getText());
                        assertFalse(((Game)field(controller, "currentGame")).isPlayoff());
                        assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
                    }
                }
                finally { stage.close(); }
            }
        });
    }

    @Test public void gamesEachAdjustmentStagesDraftAndBlocksActiveScores() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                Schedule original = field(controller, "schedule");
                assertEquals("Modify", button(controller, "generateScheduleButton").getText());
                assertTrue(spinner(controller, "gamesEachSpinner").isDisabled());
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                button(controller, "generateScheduleButton").fire();
                assertFalse(spinner(controller, "gamesEachSpinner").isDisabled());
                assertFalse(spinner(controller, "playersAdvancingSpinner").isDisabled());
                assertFalse(((javafx.scene.control.CheckBox)field(controller, "thirdPlaceGameCheckBox")).isDisabled());
                Platform.runLater(() ->
                {
                    DialogPane warning = activeDialog();
                    assertEquals("Cannot adjust games each while there is an active game score", warning.getContentText());
                    assertEquals(1, warning.getButtonTypes().size());
                    ButtonType close = warning.getButtonTypes().getFirst();
                    assertEquals("Close", close.getText());
                    ((Button)warning.lookupButton(close)).fire();
                });
                javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals(Integer.valueOf(2), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(3), spinner(controller, "player1Spinner").getValue());
                spinner(controller, "player1Spinner").getValueFactory().setValue(0);
                answerNextDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
                javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.DOWN, false, false, false, false));
                assertSame(original, field(controller, "schedule"));
                assertEquals(Boolean.TRUE, field(controller, "editingBracket"));
                Platform.runLater(() ->
                {
                    DialogPane dialog = activeDialog();
                    assertEquals("Adjust Games Each", dialog.getHeaderText());
                    ((ToggleButton)dialog.lookup("#length-longer")).setSelected(true);
                    ButtonType select = dialog.getButtonTypes().stream()
                        .filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow();
                    ((Button)dialog.lookupButton(select)).fire();
                });
                javafx.event.Event.fireEvent(spinner(controller, "gamesEachSpinner"), new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.DOWN, false, false, false, false));
                assertEquals(Integer.valueOf(3), spinner(controller, "gamesEachSpinner").getValue());
                assertSame(original, field(controller, "schedule"));
                assertEquals("Confirm", button(controller, "generateScheduleButton").getText());
                assertFalse(spinner(controller, "gamesEachSpinner").isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNotSame(original, field(controller, "schedule"));
                assertTrue(spinner(controller, "gamesEachSpinner").isDisabled());
                assertEquals("Modify", button(controller, "generateScheduleButton").getText());
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void integratedKeepStatsRestartAndWithdrawalWithViewerOpen() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            MainController controller = null;
            try
            {
                controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage viewer = field(controller, "historyStage");
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                startTournament(stage, controller);
                Schedule first = field(controller, "schedule");
                answerNextDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
                button(controller, "startEndTournamentButton").fire();
                assertSame(first, field(controller, "schedule"));
                assertEquals("End Tournament", button(controller, "startEndTournamentButton").getText());
                for(int game = 0; game < 4; game++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                button(controller, "endGameButton").fire(); // Award Victors.
                finishCeremony(stage, "podiumIntro"); // End Tournament stays blocked until the podium closes.
                ArrayList<Player> roster = field(controller, "players");
                var kept = new java.util.IdentityHashMap<Player, Player.Statistics>();
                for(Player player : roster) kept.put(player, player.statistics());
                assertTrue("The finished standings hold medals", roster.stream().anyMatch(player -> player.getPlacement() > 0));
                answerNextDialog(ButtonBar.ButtonData.NO); // Keep Stats.
                button(controller, "startEndTournamentButton").fire();
                assertTrue(((Schedule)field(controller, "schedule")).isEmpty());
                // A finished tournament resets with the same animations as an early end, with no game left to unload.
                assertFalse("No game is left to unload", (boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying"));
                javafx.scene.Group textOverlay = field(field(controller, "textMotion"), "overlay");
                assertTrue("The round title fades away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                assertTrue(roster.stream().allMatch(player -> player.getPlacement() == 0));
                letAnimationRun(0.05);
                Object award = field(controller, "standingAward");
                assertTrue("Medal rows sweep back to colour", (boolean)invoke(award, "isPlaying"));
                letAnimationRun(0.8);
                assertFalse((boolean)invoke(award, "isPlaying"));
                assertTrue("Nothing is left behind", textOverlay.getChildren().stream().noneMatch(javafx.scene.image.ImageView.class::isInstance));
                // Setup returns to the defaults for this roster, not the last tournament's choices.
                assertEquals(Integer.valueOf(roster.size() - 1), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(0), spinner(controller, "playersAdvancingSpinner").getValue());
                assertTrue(log.getItems().isEmpty());
                assertTrue(button(controller, "viewGameHistoryButton").isDisabled());
                for(Player player : roster) assertEquals(kept.get(player), player.statistics());

                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                assertEquals(4, log.getItems().size());
                startTournament(stage, controller);
                Game result = field(controller, "currentGame");
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                TableView<Player> table = field(controller, "playersTableView");
                table.getSelectionModel().select(result.getWinner());
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                assertEquals(3, roster.size());
                for(Player player : roster) assertEquals("Only second-tournament result is discounted",
                    kept.get(player), player.statistics());
                assertTrue(log.getItems().stream().anyMatch(Game::isDiscounted));
            }
            finally
            {
                if(controller != null)
                {
                    Stage viewer = field(controller, "historyStage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void integratedBracketOnlyWithByesBronzeAndFrozenStats()
        throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            MainController controller = null;
            try
            {
                controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(5);
                ((javafx.scene.control.CheckBox)field(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                answerNextDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
                button(controller, "startEndTournamentButton").fire();
                assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
                assertNull(showingIntro(stage, "openingIntro"));
                assertNull(showingIntro(stage, "playoffIntro"));
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                Schedule schedule = field(controller, "schedule");
                assertTrue(schedule.playoffsStarted());
                assertEquals(5, schedule.getNumGamesRemaining()); // Four elimination games plus bronze.
                skipAndContinuePlayoffIntro(stage, controller);
                assertFalse(spinner(controller, "player1Spinner").isDisabled());
                Parent root = stage.getScene().getRoot();
                Button endGame = button(controller, "endGameButton");
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Spinner<Integer> otherScore = spinner(controller, "player2Spinner");
                Label firstLabel = field(controller, "player1ScoreLabel");
                Label secondLabel = field(controller, "player2ScoreLabel");
                for(int game = 0; game < 5; game++)
                {
                    Game current = field(controller, "currentGame");
                    assertTrue(current.isReady());
                    assertNull(root.lookup("#finalIntro"));
                    assertNull(showingIntro(stage, "finalIntro"));
                    if(current.isThirdPlace())
                    {
                        assertEquals(current.getPlayerA().getName(), firstLabel.getText());
                        assertEquals(current.getPlayerB().getName(), secondLabel.getText());
                        assertFalse(score.isDisabled());
                        assertFalse(otherScore.isDisabled());
                        assertEquals("End Game", endGame.getText());
                    }
                    if(current == schedule.getChampionshipGame())
                    {
                        assertEquals("", firstLabel.getText());
                        assertEquals("", secondLabel.getText());
                        assertTrue(score.isDisabled());
                        assertTrue(otherScore.isDisabled());
                        assertEquals(Integer.valueOf(0), score.getValue());
                        assertEquals(Integer.valueOf(0), otherScore.getValue());
                        assertEquals("Start Final", endGame.getText());
                        assertFalse(endGame.isDisabled());

                        endGame.fire();
                        Stage intro = showingIntro(stage, "finalIntro");
                        assertNotNull(intro);
                        assertFalse(current.getPlayed());
                        assertNull(current.getScoreA());
                        assertNull(current.getScoreB());
                        assertEquals("Final", intro.getTitle());
                        assertEquals(Modality.WINDOW_MODAL, intro.getModality());
                        assertFalse(intro.isFullScreen());
                        assertFalse(intro.isResizable());
                        assertTrue(intro.getWidth() <= stage.getWidth() * 0.72 + 1);
                        assertTrue(intro.getHeight() <= stage.getHeight() * 0.72 + 1);
                        Button continueButton = (Button)intro.getScene().lookup("#continueFinalIntro");
                        assertNotNull(continueButton);
                        assertEquals("Continue", continueButton.getText());
                        assertFalse(continueButton.isVisible());
                        assertTrue(endGame.isDisabled());
                        assertTrue(score.isDisabled());
                        root.applyCss();
                        root.layout();
                        letAnimationRun(5.1);
                        assertTrue(intro.isShowing());
                        assertFalse(continueButton.isVisible());
                        assertTrue(continueButton.isDisabled());
                        assertTrue(score.isDisabled());
                        for(int step = 0; step < 40 && !continueButton.isVisible(); step++)
                            letAnimationRun(0.5);
                        assertTrue(continueButton.isVisible());
                        assertFalse(continueButton.isDisabled());
                        assertTrue(score.isDisabled());
                        continueCeremony(intro, continueButton);
                        root.applyCss();
                        root.layout();
                        assertFalse(intro.isShowing());
                        // The final is ready to score, and End Game waits for a score that can end it.
                        assertTrue(endGame.isDisabled());
                        assertFalse(score.isDisabled());
                        assertFalse(otherScore.isDisabled());
                        assertSame(current, field(controller, "currentGame"));
                        assertFalse(current.getPlayed());
                        assertEquals(DynamicColouringUtilities.scoreCardBackground(current.getPlayerA().getColour()),
                            firstLabel.getBackground());
                        assertEquals(DynamicColouringUtilities.scoreCardBackground(current.getPlayerB().getColour()),
                            secondLabel.getBackground());
                    }
                    score.getValueFactory().setValue(11);
                    endGame.fire();
                    assertEquals(Integer.valueOf(11), current.getScoreA());
                    if(current == schedule.getChampionshipGame())
                    {
                        var startTimes = standingDelays(controller);
                        assertEquals("1st and 2nd are awarded by the final", 2, startTimes.size());
                        for(double delay : startTimes.values())
                            assertEquals("Finalists receive their trophies together", 0, delay, 0.01);
                    }

                    if(game == 1 || game == 3 || game == 4)
                    {
                        assertNull("A round recap plays only when advancing to another round", showingIntro(stage, "playoffIntro"));
                        continue;
                    }

                    Stage recap = showingIntro(stage, "playoffIntro");
                    assertNotNull("Expected a recap after the last game in the round", recap);
                    if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
                        assertEquals("The recap starts inside the portal", 0, recap.getOpacity(), 0.01);
                    assertNull(showingIntro(stage, "finalIntro"));
                    assertEquals("", firstLabel.getText());
                    assertEquals("", secondLabel.getText());
                    int nextRound = schedule.getRoundIndex(game + 1);
                    for(Game match : schedule.getGamesInRound(nextRound))
                    {
                        String beforeA = match.getSlotA().getSourceGame() == null ? match.getPlayerA().getName() : "TBD";
                        String beforeB = match.getSlotB().getSourceGame() == null ? match.getPlayerB().getName() : "TBD";
                        assertEquals(beforeA, bracketSlot(recap, match, 0).getText());
                        assertEquals(beforeB, bracketSlot(recap, match, 1).getText());
                    }
                    assertSame(recap, skipPlayoffIntro(stage, controller));
                    for(Game match : schedule.getGamesInRound(nextRound))
                    {
                        assertEquals(match.getPlayerA().getName(), bracketSlot(recap, match, 0).getText());
                        assertEquals(match.getPlayerB().getName(), bracketSlot(recap, match, 1).getText());
                    }
                    continueCeremony(recap, (Button)recap.getScene().lookup("#continuePlayoffIntro"));
                    assertSame(schedule.getGame(game + 1), field(controller, "currentGame"));
                    // The next game is ready to score, and End Game waits for a score that can end it.
                    assertFalse(score.isDisabled());
                    assertTrue(endGame.isDisabled());
                }
                assertEquals(0, schedule.getNumGamesRemaining());
                assertTrue(endGame.isDisabled());
                assertTrue(score.isDisabled());
                assertTrue(otherScore.isDisabled());
                ArrayList<Player> roster = field(controller, "players");
                for(Player player : roster) assertEquals(0, player.getGamesPlayed());
                for(int position = 1; position <= 3; position++)
                {
                    final int expected = position;
                    assertEquals(1, roster.stream().filter(player -> player.getPlacement() == expected).count());
                }
                Stage viewer = field(controller, "historyStage");
                var pages = (javafx.scene.control.Pagination)viewer.getScene().lookup("#historyPagination");
                pages.setCurrentPageIndex(schedule.getNumRounds() - 1);
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                assertEquals(2, log.getItems().size());
                for(Game game : log.getItems()) assertTrue(game.getPlayed());
            }
            finally
            {
                if(controller != null)
                {
                    Stage viewer = field(controller, "historyStage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }

    @Test public void singleGameBracketShowsPlayoffIntroThenStartFinal() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                Schedule schedule = field(controller, "schedule");
                Game championship = schedule.getChampionshipGame();
                assertNotNull(championship);
                assertEquals(1, schedule.getNumGamesRemaining());

                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                button(controller, "startEndTournamentButton").fire();
                assertNull(showingIntro(stage, "openingIntro"));
                assertNull(showingIntro(stage, "finalIntro"));
                skipAndContinuePlayoffIntro(stage, controller);
                assertNull(showingIntro(stage, "finalIntro"));
                assertSame(championship, field(controller, "currentGame"));

                Button startFinal = button(controller, "endGameButton");
                assertEquals("Start Final", startFinal.getText());
                assertFalse(startFinal.isDisabled());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                startFinal.fire();
                Stage finalIntro = showingIntro(stage, "finalIntro");
                assertNotNull(finalIntro);
                assertEquals("Final", finalIntro.getTitle());
                assertFalse(championship.getPlayed());
                assertEquals(1, schedule.getNumGamesRemaining());
                assertTrue(startFinal.isDisabled());
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void bracketOnlyShuffleShowsPlayoffIntroBeforeScoring() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            var transitions = new ArrayList<String>();
            ListChangeListener<Window> observe = change -> {
                while(change.next())
                    for(Window window : change.getAddedSubList())
                        if(window instanceof Popup popup && popup.getOwnerWindow() instanceof Stage intro
                            && intro.getOwner() == stage)
                        {
                            String id = intro.getScene().getRoot().getId();
                            if("openingIntro".equals(id) || "playoffIntro".equals(id)) transitions.add(id);
                        }
            };
            Window.getWindows().addListener(observe);
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(5);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.YES); // Shuffle seed order.
                List<Player> unshuffled = new ArrayList<>(((TableView<Player>)field(controller, "playersTableView")).getItems());
                button(controller, "startEndTournamentButton").fire();
                if(!unshuffled.equals(((TableView<Player>)field(controller, "playersTableView")).getItems()))
                    assertTrue("The shuffled seeds slide into place", (boolean)invoke(field(controller, "standingsReorder"), "isPlaying"));
                Schedule schedule = field(controller, "schedule");
                Game first = schedule.getGame(0);
                Stage ceremony = showingIntro(stage, "openingIntro");
                for(int step = 0; step < 60 && ceremony == null; step++)
                {
                    letAnimationRun(0.05);
                    ceremony = openIntro(stage, "openingIntro");
                }
                assertNotNull(ceremony);
                assertEquals(Modality.WINDOW_MODAL, ceremony.getModality());
                assertNull(showingIntro(stage, "playoffIntro"));
                // The seeds are locked in and shown everywhere before the ceremony introduces the first game.
                assertTrue(schedule.playoffsStarted());
                assertTrue(button(controller, "endGameButton").isDisabled());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                assertTrue(spinner(controller, "player2Spinner").isDisabled());
                Label leftPlayer = (Label)ceremony.getScene().lookup("#openingPlayerA");
                Label rightPlayer = (Label)ceremony.getScene().lookup("#openingPlayerB");
                assertNotNull(leftPlayer);
                assertNotNull(rightPlayer);
                assertNull(ceremony.getScene().lookup("#continueOpeningIntro"));
                for(int step = 0; step < 260 && ceremony.isShowing(); step++) letAnimationRun(0.05);
                assertFalse(ceremony.isShowing());
                assertTrue(schedule.playoffsStarted());
                assertEquals(first.getPlayerA().getName(), leftPlayer.getText());
                assertEquals(first.getPlayerB().getName(), rightPlayer.getText());
                skipAndContinuePlayoffIntro(stage, controller);
                if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
                    assertEquals(List.of("openingIntro", "openingIntro", "playoffIntro", "playoffIntro"), transitions);
                assertSame(first, field(controller, "currentGame"));
                assertFalse(spinner(controller, "player1Spinner").isDisabled());
                assertFalse(spinner(controller, "player2Spinner").isDisabled());
            }
            finally
            {
                Window.getWindows().removeListener(observe);
                stage.close();
            }
        });
    }

    @Test public void newcomerIsImmediatelySortedIntoStandings() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                TableView<Player> table = field(controller, "playersTableView");
                for(int i = 1; i < 4; i++) assertTrue(table.getItems().get(i-1).compareTo(table.getItems().get(i)) <= 0);
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "addPlayerButton").fire();
                Player newcomer = table.getSelectionModel().getSelectedItem();
                assertTrue(table.getItems().contains(newcomer));
                for(int i = 1; i < table.getItems().size(); i++)
                    assertTrue("Standings are sorted immediately after addition",
                        table.getItems().get(i - 1).compareTo(table.getItems().get(i)) <= 0);
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void renamedPlayerCrossfadesInTheOpenBracket() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                skipAndContinuePlayoffIntro(stage, controller);
                button(controller, "viewBracketButton").fire();
                letAnimationRun(1.5);
                Stage bracket = field(controller, "bracketStage");
                assertTrue(bracket.isShowing());

                TableView<Player> table = field(controller, "playersTableView");
                Player renamed = table.getItems().getFirst();
                String before = renamed.getName();
                assertTrue("The player is named in the bracket", bracket.getScene().getRoot().lookupAll(".bracket-player")
                    .stream().anyMatch(node -> node instanceof Label label && before.equals(label.getText())));
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, table.getItems().indexOf(renamed), nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                try
                {
                    var handler = MainController.class.getDeclaredMethod("onNameEditCommit", javafx.scene.control.TableColumn.CellEditEvent.class);
                    handler.setAccessible(true);
                    handler.invoke(controller, commit);
                }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }

                letAnimationRun(0.05);
                Object bracketMotion = field(field(controller, "bracketController"), "textMotion");
                java.util.Map<?, ?> changes = field(bracketMotion, "changes");
                assertFalse("The bracket crossfades the new name", changes.isEmpty());
                assertTrue(bracket.getScene().getRoot().lookupAll(".bracket-player")
                    .stream().anyMatch(node -> node instanceof Label label && "Nova".equals(label.getText())));
                letAnimationRun(0.5);
                assertTrue("The crossfade finishes", changes.isEmpty());

                // When the final has a winner, the champion line fades in rather than popping up.
                Schedule schedule = field(controller, "schedule");
                for(Schedule.Round round : schedule.getPlayoffRounds())
                    for(Game game : round.getGames()) if(!game.getPlayed()) game.finish(11, 5);
                invoke(controller, "refreshBracketView");
                Label status = field(field(controller, "bracketController"), "bracketStatusLabel");
                assertTrue(status.getText().startsWith("Champion: "));
                letAnimationRun(0.08);
                assertTrue("The champion line fades in", status.getOpacity() > 0.01 && status.getOpacity() < 0.99);
                letAnimationRun(0.4);
                assertEquals(1, status.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void bracketFadesOutAndBackInWhenItsShapeChanges() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1);
                button(controller, "viewBracketButton").fire();
                letAnimationRun(1.5);
                Object bracket = field(controller, "bracketController");
                javafx.scene.layout.Pane diagram = field(bracket, "bracketPane");
                assertFalse(diagram.getChildren().isEmpty());
                assertEquals(1, diagram.getOpacity(), 0.01);
                int cards = (int)diagram.getChildren().stream().filter(node -> node.getStyleClass().contains("bracket-match")).count();

                // Two advancing instead of four: the old bracket fades out completely before the new one appears.
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(0.1);
                assertTrue("The old bracket fades out first", diagram.getOpacity() < 0.99);
                assertEquals("The old shape stays until it has faded", cards,
                    diagram.getChildren().stream().filter(node -> node.getStyleClass().contains("bracket-match")).count());
                letAnimationRun(0.2);
                long newCards = diagram.getChildren().stream().filter(node -> node.getStyleClass().contains("bracket-match")).count();
                assertTrue("The new shape is drawn while hidden", newCards < cards);
                assertTrue("Then it fades back in", diagram.getOpacity() < 0.99);
                letAnimationRun(0.4);
                assertEquals(1, diagram.getOpacity(), 0.01);

                // Nobody advancing: the bracket simply fades away and the message appears.
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(0);
                letAnimationRun(0.1);
                assertTrue(diagram.getOpacity() < 0.99);
                letAnimationRun(0.6);
                assertTrue("The bracket is gone", diagram.getChildren().isEmpty());
                Label status = field(bracket, "bracketStatusLabel");
                assertEquals("No playoff bracket", status.getText());
                assertEquals(1, status.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void advancingPlayersLoadIntoTheOpenBracketBeforeTheRoundAnimation() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1);
                button(controller, "viewBracketButton").fire();
                letAnimationRun(1.5);
                Object bracket = field(controller, "bracketController");
                javafx.scene.layout.Pane diagram = field(bracket, "bracketPane");

                // Note whether players loaded into the bracket, and whether that had finished when the round animation opened.
                boolean[] loaded = {false};
                Boolean[] stillLoadingAtIntro = {null};
                Boolean[] loadedBeforeCeremony = {null};
                ListChangeListener<Node> watchLoads = change -> {
                    while(change.next())
                        for(Node added : change.getAddedSubList())
                            if(added instanceof javafx.scene.Group) loaded[0] = true;
                };
                diagram.getChildren().addListener(watchLoads);
                ListChangeListener<Window> watchIntro = change -> {
                    while(change.next())
                        for(Window window : change.getAddedSubList())
                            if(window instanceof Stage opened && opened.getScene() != null)
                            {
                                String id = opened.getScene().getRoot().getId();
                                if("playoffIntro".equals(id) && stillLoadingAtIntro[0] == null)
                                    stillLoadingAtIntro[0] = (boolean)invoke(bracket, "isAdvancing");
                                if("openingIntro".equals(id) && loadedBeforeCeremony[0] == null)
                                    loadedBeforeCeremony[0] = loaded[0] && !(boolean)invoke(bracket, "isAdvancing");
                            }
                };
                Window.getWindows().addListener(watchIntro);
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                skipAndContinuePlayoffIntro(stage, controller);
                Window.getWindows().removeListener(watchIntro);
                assertTrue("The seeds load into the open bracket", loaded[0]);
                assertEquals("They finish before the round animation opens", Boolean.FALSE, stillLoadingAtIntro[0]);
                assertEquals("The bracket fills before the opening ceremony", Boolean.TRUE, loadedBeforeCeremony[0]);

                // A game mid-round loads its winner into the next slot, with no round animation.
                loaded[0] = false;
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                letAnimationRun(0.05);
                assertTrue("The winner loads into the final", loaded[0]);
                letAnimationRun(0.6);
                assertFalse((boolean)invoke(bracket, "isAdvancing"));
                assertTrue("Nothing is left over the cards", diagram.getChildren().stream().noneMatch(javafx.scene.Group.class::isInstance));
                assertNull("No round animation mid-round", openIntro(stage, "playoffIntro"));
                diagram.getChildren().removeListener(watchLoads);
            }
            finally { stage.close(); }
        });
    }

    @Test public void endingEarlyAnimatesEverythingThatResets() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                letAnimationRun(0.5);
                ArrayList<Player> roster = field(controller, "players");
                assertTrue("One player did not qualify", roster.stream().filter(Player::isEliminated).count() == 1);
                Label heading = field(controller, "scoreboardRoundLabel");
                assertFalse("A playoff game is on the scoreboard", heading.getText().isEmpty());

                // Answer "end early?" with Yes, then keep the stats.
                ButtonBar.ButtonData[] answers = {ButtonBar.ButtonData.YES, ButtonBar.ButtonData.NO};
                int[] answered = {0};
                javafx.animation.AnimationTimer answerer = new javafx.animation.AnimationTimer()
                {
                    DialogPane last;
                    @Override public void handle(long now)
                    {
                        if(answered[0] >= answers.length) { stop(); return; }
                        for(Window window : Window.getWindows())
                            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane
                                && pane != last && pane.getButtonTypes().stream().anyMatch(b -> b.getButtonData() == answers[answered[0]]))
                            {
                                last = pane;
                                ButtonType answer = pane.getButtonTypes().stream()
                                    .filter(b -> b.getButtonData() == answers[answered[0]]).findFirst().orElseThrow();
                                answered[0]++;
                                ((Button)pane.lookupButton(answer)).fire();
                                return;
                            }
                    }
                };
                answerer.start();
                button(controller, "startEndTournamentButton").fire();
                answerer.stop();
                assertEquals(2, answered[0]);

                // Everything resets at once, and each change animates.
                assertTrue("The game unloads from the scoreboard", (boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying"));
                javafx.scene.Group textOverlay = field(field(controller, "textMotion"), "overlay");
                assertTrue("The heading fades away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                assertTrue(roster.stream().noneMatch(Player::isEliminated));
                Object award = field(controller, "standingAward");
                letAnimationRun(0.05);
                assertTrue("Eliminated rows sweep back to colour", (boolean)invoke(award, "isPlaying"));
                letAnimationRun(0.8);
                assertFalse((boolean)invoke(award, "isPlaying"));
                assertFalse((boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying"));
                assertTrue("Nothing is left behind", textOverlay.getChildren().stream().noneMatch(javafx.scene.image.ImageView.class::isInstance));
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void gameLogCrossfadesResultsStatusesAndNames() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = field(controller, "historyView");
                java.util.Map<?, ?> changes = field(field(view, "textMotion"), "changes");
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.5);

                // A played game's score fades in and its status crossfades, icon included.
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                letAnimationRun(0.05);
                assertTrue("The score and status crossfade", changes.size() >= 2);
                Stage viewer = field(controller, "historyStage");
                assertTrue("The old icon fades over the new one", viewer.getScene().getRoot().lookupAll(".table-cell").stream()
                    .anyMatch(cell -> cell instanceof javafx.scene.control.TableCell<?, ?> status
                        && status.getGraphic() instanceof javafx.scene.layout.StackPane holder && holder.getChildren().size() == 2));
                letAnimationRun(0.6);
                assertTrue("Every crossfade finishes", changes.isEmpty());

                // A renamed player crossfades in the log too.
                TableView<Player> table = field(controller, "playersTableView");
                Player renamed = table.getItems().getFirst();
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, 0, nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                try
                {
                    var handler = MainController.class.getDeclaredMethod("onNameEditCommit", javafx.scene.control.TableColumn.CellEditEvent.class);
                    handler.setAccessible(true);
                    handler.invoke(controller, commit);
                }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
                assertEquals("Nova", renamed.getName());
                letAnimationRun(0.05);
                assertFalse("The new name crossfades in the log", changes.isEmpty());
                letAnimationRun(0.6);
                assertTrue(changes.isEmpty());
            }
            finally { stage.close(); }
        });
    }

    @Test public void gameLogSlidesBetweenRoundsLikeTheSchedule() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 9);
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = field(controller, "historyView");
                Pagination pages = field(view, "pages");
                Object slide = field(view, "roundSlide");
                java.util.Map<?, ?> titleChanges = field(field(view, "textMotion"), "changes");
                assertTrue(pages.getPageCount() > 2);

                pages.setCurrentPageIndex(2);
                assertTrue("The rows slide to the new round", (boolean)invoke(slide, "isPlaying"));
                letAnimationRun(0.08);
                assertFalse("The round title slides too", titleChanges.isEmpty());
                letAnimationRun(0.5);
                assertFalse((boolean)invoke(slide, "isPlaying"));
                assertTrue(titleChanges.isEmpty());
                Stage viewer = field(controller, "historyStage");
                for(Node row : viewer.getScene().getRoot().lookupAll(".table-row-cell"))
                {
                    assertEquals(0, row.getTranslateX(), 0.01);
                    assertEquals(1, row.getOpacity(), 0.01);
                }

                // The page marker slides back as well.
                pages.setCurrentPageIndex(0);
                letAnimationRun(0.08);
                assertTrue("The page marker slides", pages.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("marker-moving")));
                letAnimationRun(0.5);
                assertFalse(pages.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("marker-moving")));
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void gameLogGlidesADraggedGameToItsNewPlace() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 6, 5);
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = field(controller, "historyView");
                Object reorder = field(view, "reorder");
                Stage viewer = field(controller, "historyStage");
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                Game moved = log.getItems().getFirst();

                // Dropping the first game of the round in last place glides it there in the log.
                try
                {
                    var reorderGame = MainController.class.getDeclaredMethod("reorderGame", int.class, int.class);
                    reorderGame.setAccessible(true);
                    reorderGame.invoke(controller, 0, log.getItems().size()); // Dropped after the last game.
                }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
                assertSame("The log is in its new order at once", moved, log.getItems().getLast());
                assertTrue("The moved game glides to its new place", (boolean)invoke(reorder, "isPlaying"));
                letAnimationRun(0.15);
                assertTrue("Other refreshes do not cut it short", (boolean)invoke(reorder, "isPlaying"));
                letAnimationRun(0.6);
                assertFalse((boolean)invoke(reorder, "isPlaying"));
                for(Node row : viewer.getScene().getRoot().lookupAll(".table-row-cell"))
                    assertEquals(0, row.getTranslateY(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void gameLogRevealsAndClearsAlongsideTheSchedule() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 9);
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = field(controller, "historyView");
                Object reveal = field(view, "reveal");
                Pagination pages = field(view, "pages");
                Stage viewer = field(controller, "historyStage");
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                pages.setCurrentPageIndex(2);
                letAnimationRun(0.5);

                // Regenerating jumps the log back to the first round and reveals it with the schedule.
                button(controller, "generateScheduleButton").fire();
                assertEquals("The log jumps to the round being revealed", 0, pages.getCurrentPageIndex());
                assertTrue("The log reveals its games", (boolean)invoke(reveal, "isPlaying"));
                assertTrue("Its pages wait for the reveal", pages.isDisabled());
                for(int wait = 0; wait < 60 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                assertFalse(pages.isDisabled());
                for(Node row : viewer.getScene().getRoot().lookupAll(".table-row-cell"))
                    assertEquals(1, row.getOpacity(), 0.01);

                // Changing the setup clears the log in reverse, keeping its games until they have swept out.
                int shown = log.getItems().size();
                assertTrue(shown > 0);
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(3);
                assertTrue("The log clears in reverse", (boolean)invoke(reveal, "isClearing"));
                assertEquals("Its games stay until they have swept out", shown, log.getItems().size());
                for(int wait = 0; wait < 60 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                assertTrue(log.getItems().isEmpty());
                assertEquals("No Schedule", ((Label)field(view, "roundTitle")).getText());
            }
            finally { stage.close(); }
        });
    }

    @Test public void removingAPlayerMidTournamentUnloadsTheScoreboardAndGlidesTheStandings() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 6, 5);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                for(int game = 0; game < 3; game++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                }
                letAnimationRun(1);
                TableView<Player> table = field(controller, "playersTableView");
                Player leader = table.getItems().getFirst();
                Label firstCard = field(controller, "player1ScoreLabel");
                String shownBefore = firstCard.getText();
                List<Player> orderBefore = new ArrayList<>(table.getItems());

                // Removing the leader re-sorts the standings and changes the game on the scoreboard.
                table.getSelectionModel().select(leader);
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ToggleButton choice = java.util.stream.Stream.of("same", "shorter", "longer")
                        .map(option -> (ToggleButton)pane.lookup("#length-" + option))
                        .filter(option -> option != null && !option.isDisabled()).findFirst().orElseThrow();
                    choice.setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "removePlayerButton").fire();
                if(!shownBefore.equals(firstCard.getText()))
                    assertTrue("The scoreboard unloads and loads the new game",
                        (boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying"));
                List<Player> remainingBefore = new ArrayList<>(orderBefore);
                remainingBefore.remove(leader);
                if(!remainingBefore.equals(table.getItems()))
                    assertTrue("The standings glide to their new order", (boolean)invoke(field(controller, "standingsReorder"), "isPlaying"));
                for(int wait = 0; wait < 80 && ((boolean)invoke(field(controller, "scoreboardTransition"), "isPlaying")
                    || (boolean)invoke(field(controller, "standingsReorder"), "isPlaying")); wait++) letAnimationRun(0.05);
                assertFalse((boolean)invoke(field(controller, "standingsReorder"), "isPlaying"));
                for(Node row : table.lookupAll(".table-row-cell")) assertEquals(0, row.getTranslateY(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void tableGrowthPageNumbersAndEmptyRoundsEaseIn() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 2; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.5);

                // Adding a player eases the table taller rather than jumping.
                TableView<Player> table = field(controller, "playersTableView");
                double before = table.getHeight();
                button(controller, "addPlayerButton").fire();
                double target = table.getPrefHeight();
                letAnimationRun(0.05);
                assertTrue("The table eases taller", table.getPrefHeight() > before - 0.5 && table.getPrefHeight() < target + 60);
                letAnimationRun(0.4);
                assertTrue("It settles at its new height", table.getHeight() > before + 1);

                // Generating a schedule crossfades the page numbers to the new count.
                button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(9);
                Pagination pages = field(controller, "roundsPagination");
                button(controller, "generateScheduleButton").fire();
                assertTrue(pages.getPageCount() > 1);
                Node numbers = pages.lookup(".control-box");
                javafx.scene.Group textOverlay = field(field(controller, "textMotion"), "overlay");
                assertTrue("The old ones fade away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                letAnimationRun(0.05);
                assertTrue("The new page numbers fade in", numbers.getOpacity() < 0.99);
                letAnimationRun(0.5);
                assertEquals(1, numbers.getOpacity(), 0.01);

                // The game log's empty-round message fades in once a clear has swept the games away.
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = field(controller, "historyView");
                Label empty = field(view, "emptyMessage");
                double[] faintest = {1};
                empty.opacityProperty().addListener((property, was, now) -> faintest[0] = Math.min(faintest[0], now.doubleValue()));
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(3);
                for(int wait = 0; wait < 60 && (boolean)invoke(field(view, "reveal"), "isPlaying"); wait++) letAnimationRun(0.05);
                letAnimationRun(0.4);
                assertTrue("The empty message fades in", faintest[0] < 0.5);
                assertEquals(1, empty.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void scrollbarsOnlyAppearWhenNeededAndFadeBackAfterEverySweep() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                TableView<Player> table = field(controller, "playersTableView");
                java.util.function.Supplier<javafx.scene.control.ScrollBar> tableBar = () -> table.lookupAll(".scroll-bar").stream()
                    .filter(node -> node instanceof javafx.scene.control.ScrollBar bar && bar.getOrientation() == javafx.geometry.Orientation.VERTICAL)
                    .map(javafx.scene.control.ScrollBar.class::cast).findFirst().orElse(null);

                // Growing for each new player never needs a scrollbar on the way.
                for(int i = 0; i < 4; i++)
                {
                    button(controller, "addPlayerButton").fire();
                    for(int frame = 0; frame < 6; frame++)
                    {
                        letAnimationRun(0.03);
                        var bar = tableBar.get();
                        assertTrue("No scrollbar while the table grows", bar == null || !bar.isVisible());
                    }
                }

                // A schedule long enough to scroll brings its scrollbar back with a fade after every sweep.
                for(int i = 0; i < 20; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.5);
                ListView<Game> list = field(controller, "scheduleListView");
                Object reveal = field(controller, "scheduleReveal");
                for(String action : List.of("Generate", "Regenerate"))
                {
                    button(controller, "generateScheduleButton").fire();
                    for(int wait = 0; wait < 120 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                    var bar = list.lookupAll(".scroll-bar").stream()
                        .filter(node -> node instanceof javafx.scene.control.ScrollBar shown && shown.isVisible()
                            && shown.getOrientation() == javafx.geometry.Orientation.VERTICAL)
                        .findFirst().orElse(null);
                    org.junit.Assume.assumeNotNull(bar);
                    // Once the sweep ends, the scrollbar only ever brightens: no flicker back down.
                    List<Double> values = new ArrayList<>();
                    javafx.beans.value.ChangeListener<Number> record = (property, was, now) -> values.add(now.doubleValue());
                    bar.opacityProperty().addListener(record);
                    letAnimationRun(0.03);
                    assertTrue(action + " fades the scrollbar back in", bar.getOpacity() < 0.99);
                    letAnimationRun(0.8);
                    bar.opacityProperty().removeListener(record);
                    assertEquals(1, bar.getOpacity(), 0.01);
                    for(int i = 1; i < values.size(); i++)
                        assertTrue(action + " never flickers: " + values, values.get(i) >= values.get(i - 1) - 0.001);
                }

                // Paging from a one-game final back to a long round brings the scrollbar back with a fade too.
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                for(int wait = 0; wait < 120 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                Pagination pages = field(controller, "roundsPagination");
                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                letAnimationRun(1);
                java.util.function.Supplier<javafx.scene.control.ScrollBar> scheduleBar = () -> list.lookupAll(".scroll-bar").stream()
                    .filter(node -> node instanceof javafx.scene.control.ScrollBar shown
                        && shown.getOrientation() == javafx.geometry.Orientation.VERTICAL)
                    .map(javafx.scene.control.ScrollBar.class::cast).findFirst().orElse(null);
                org.junit.Assume.assumeTrue(scheduleBar.get() == null || !scheduleBar.get().isVisible());
                double[] faintest = {1};
                javafx.scene.control.ScrollBar bar = scheduleBar.get();
                org.junit.Assume.assumeNotNull(bar);
                bar.opacityProperty().addListener((property, was, now) -> faintest[0] = Math.min(faintest[0], now.doubleValue()));
                pages.setCurrentPageIndex(0);
                letAnimationRun(1);
                assertTrue(bar.isVisible());
                assertTrue("A scrollbar appearing on a longer round fades in", faintest[0] < 0.5);
                assertEquals(1, bar.getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void playersTableFillsThePlayersPanelBeforeScrolling() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                TableView<Player> table = field(controller, "playersTableView");
                VBox panel = field(controller, "leftVBox");
                VBox heading = field(controller, "leftTopVBox");
                for(int i = 0; i < 30; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.5);
                // The table uses all the room in the players panel below its heading, less a small margin.
                double room = panel.getHeight() - heading.getHeight() - panel.getSpacing() - 24;
                assertEquals("The table measures the players panel", room, table.getPrefHeight(), 1);

                // With only a few players it is no taller than its rows.
                for(int i = 0; i < 27; i++)
                {
                    table.getSelectionModel().selectFirst();
                    button(controller, "removePlayerButton").fire();
                }
                letAnimationRun(0.5);
                assertTrue("Three players need no scrolling", table.getPrefHeight() < room);
            }
            finally { stage.close(); }
        });
    }

    @Test public void clickingTheDisabledBracketButtonExplainsTheSpotLimit() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 34; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(33);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1);
                Button bracket = button(controller, "viewBracketButton");
                assertTrue("The bracket button stays disabled", bracket.isDisabled());
                assertNull(stage.getScene().getRoot().lookup(".schedule-lock-text"));

                // Clicking it anyway shows the same notice as a locked game, saying why.
                var bounds = bracket.localToScene(bracket.getLayoutBounds());
                javafx.event.Event.fireEvent(bracket, new MouseEvent(MouseEvent.MOUSE_PRESSED, bounds.getCenterX(), bounds.getCenterY(),
                    bounds.getCenterX(), bounds.getCenterY(), MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
                letAnimationRun(0.2);
                var message = (Label)stage.getScene().getRoot().lookup(".schedule-lock-text");
                assertNotNull("A notice explains why", message);
                assertEquals("Bracket view opens once 32 players remain", message.getText());
                assertTrue(bracket.isDisabled());
                letAnimationRun(2.5);
                assertNull("The notice closes itself", stage.getScene().getRoot().lookup(".schedule-lock-text"));
            }
            finally { stage.close(); }
        });
    }

    @Test public void aLargeBracketOpensOnceThirtyTwoPlayersRemain() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 34; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(33);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1);
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);

                // Too many players to show, so the playoffs begin with no round animation.
                letAnimationRun(1.5);
                assertNull("No round animation for a bracket too large to show", openIntro(stage, "playoffIntro"));
                Button bracket = button(controller, "viewBracketButton");
                assertTrue(bracket.isDisabled());
                assertFalse("The opening game can be scored", spinner(controller, "player1Spinner").isDisabled());

                // Playing the one opening game leaves 32 players, so the round animation and bracket return.
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                Stage intro = skipPlayoffIntro(stage, controller);
                assertEquals("The round animation shows the bracket from the round of 32", 5,
                    intro.getScene().getRoot().lookupAll(".bracket-round-title").size());
                assertEquals("Every player left is placed, byes included", 32,
                    intro.getScene().getRoot().lookupAll(".bracket-seed-slot").size());
                continuePlayoffIntro(stage, intro);
                assertFalse("The bracket can be viewed now", bracket.isDisabled());
                bracket.fire();
                letAnimationRun(1.5);
                Object view = field(controller, "bracketController");
                javafx.scene.layout.Pane diagram = field(view, "bracketPane");
                assertEquals("Only the rounds left are shown", 5, diagram.lookupAll(".bracket-round-title").size());
                assertEquals(31, diagram.lookupAll(".bracket-match").size());
            }
            finally { stage.close(); }
        });
    }

    @Test public void rapidViewerRequestsPlayTheirPortalsInOrder() throws Exception
    {
        onFxThread(() ->
        {
            if(!Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW)) return;
            Stage owner = new Stage();
            try
            {
                MainController controller = main(owner);
                for(int index = 0; index < 4; index++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                button(controller, "viewBracketButton").fire();
                Stage history = field(controller, "historyStage");
                Stage bracket = field(controller, "bracketStage");
                var animations = new ArrayList<Window>();
                var overlayCounts = new ArrayList<Long>();
                ListChangeListener<Window> observe = change -> {
                    while(change.next())
                        for(Window window : change.getAddedSubList())
                            if(window instanceof Popup popup &&
                                (popup.getOwnerWindow() == history || popup.getOwnerWindow() == bracket))
                            {
                                animations.add(popup.getOwnerWindow());
                                overlayCounts.add(Window.getWindows().stream().filter(Popup.class::isInstance).count());
                            }
                };
                Window.getWindows().addListener(observe);
                try
                {
                    Event.fireEvent(history, new WindowEvent(history, WindowEvent.WINDOW_CLOSE_REQUEST));
                    for(int step = 0; step < 80 && (history.isShowing() || bracket.getOpacity() < 1); step++)
                        letAnimationRun(0.05);
                    assertEquals(List.of(history, bracket, history), animations);
                    assertEquals(List.of(1L, 1L, 1L), overlayCounts);
                    assertFalse(history.isShowing());
                    assertTrue(bracket.isShowing());
                    assertEquals(1, bracket.getOpacity(), 0);
                }
                finally { Window.getWindows().removeListener(observe); }
            }
            finally { owner.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void historyWindowTracksScoresReorderingAndDiscountsWithoutEditing() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            MainController controller = null;
            try
            {
                controller = main(stage);
                assertTrue(button(controller, "viewGameHistoryButton").isDisabled());
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(4);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                ((javafx.scene.control.CheckBox)field(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage viewer = field(controller, "historyStage");
                assertTrue(viewer.isShowing());
                Parent root = viewer.getScene().getRoot();
                TableView<Game> table = (TableView<Game>)root.lookup("#gameHistoryTable");
                javafx.scene.control.Pagination pages = (javafx.scene.control.Pagination)root.lookup("#historyPagination");
                Schedule schedule = field(controller, "schedule");
                assertEquals(schedule.getGamesInRound(0), table.getItems());
                root.applyCss();
                root.layout();
                double headerHeight = table.lookup(".column-header-background").getLayoutBounds().getHeight();
                double sixRowHeight = headerHeight + 6 * table.getFixedCellSize()
                    + table.getInsets().getTop() + table.getInsets().getBottom();
                assertEquals(sixRowHeight, table.getHeight(), 1);
                assertFalse(table.isEditable());
                assertNull(table.getSelectionModel());
                for(var column : table.getColumns())
                {
                    assertFalse(column.isSortable());
                    assertFalse(column.isReorderable());
                    assertFalse(column.isEditable());
                }
                assertEquals("", table.getColumns().get(1).getCellData(0));
                assertEquals("Upcoming", table.getColumns().get(3).getCellData(0));
                pages.setCurrentPageIndex(schedule.getNumRounds() - 1);
                root.applyCss();
                root.layout();
                assertEquals("Short rounds keep six rows of space", sixRowHeight, table.getHeight(), 1);
                int placementRows = 0;
                for(var node : table.lookupAll(".history-player-a"))
                    if(node instanceof javafx.scene.control.TableCell<?,?> cell && !cell.isEmpty())
                    {
                        Game game = (Game)cell.getTableRow().getItem();
                        var border = cell.getBorder().getStrokes().getFirst();
                        assertEquals(7, border.getWidths().getLeft(), 0.01);
                        assertEquals(javafx.scene.paint.Color.web(game.isThirdPlace() ? "#bf805b" : "#c9a24d"),
                            border.getLeftStroke());
                        placementRows++;
                    }
                assertEquals(2, placementRows);
                pages.setCurrentPageIndex(0);
                Game moved = schedule.getGame(3);
                try
                {
                    var reorder = MainController.class.getDeclaredMethod("reorderGame", int.class, int.class);
                    reorder.setAccessible(true);
                    reorder.invoke(controller, 3, 0);
                }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
                assertSame(moved, table.getItems().getFirst());
                assertEquals(schedule.getGamesInRound(0), table.getItems());

                pages.setCurrentPageIndex(1);
                assertEquals(schedule.getGamesInRound(1), table.getItems());
                button(controller, "viewGameHistoryButton").fire();
                assertSame(viewer, field(controller, "historyStage"));
                assertEquals(1, pages.getCurrentPageIndex());
                pages.setCurrentPageIndex(0);
                startTournament(stage, controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                spinner(controller, "player2Spinner").getValueFactory().setValue(7);
                button(controller, "endGameButton").fire();
                assertEquals("11–7", table.getColumns().get(1).getCellData(0));
                assertEquals("Played", table.getColumns().get(3).getCellData(0));
                assertEquals(moved.getPlayerA().getName(), table.getColumns().get(0).getCellData(0));
                assertEquals(moved.getPlayerB().getName(), table.getColumns().get(2).getCellData(0));

                ((TableView<Player>)field(controller, "playersTableView")).getSelectionModel().select(moved.getWinner());
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                schedule = field(controller, "schedule");
                assertEquals(schedule.getGamesInRound(0), table.getItems());
                assertEquals("Discounted", table.getColumns().get(3).getCellData(0));
                assertEquals("11–7", table.getColumns().get(1).getCellData(0));
                root.applyCss();
                root.layout();
                boolean statusRendered = false;
                for(var node : table.lookupAll(".table-cell"))
                    if(node instanceof javafx.scene.control.TableCell<?,?> cell && "Discounted".equals(cell.getText()))
                    {
                        statusRendered = true;
                        assertEquals(javafx.scene.paint.Color.web("#f18a8a"), cell.getTextFill());
                        for(var text : cell.lookupAll(".text"))
                            if(text instanceof Text t) assertFalse(t.isStrikethrough());
                    }
                assertTrue(statusRendered);
                // Playoff placeholders are visible before seeds are locked, then resolve to names.
                int firstPlayoff = schedule.getRoundRobinRounds().size();
                pages.setCurrentPageIndex(firstPlayoff);
                Game matchup = table.getItems().getFirst();
                String seedA = "Seed " + matchup.getSlotA().getSeed();
                String seedB = "Seed " + matchup.getSlotB().getSeed();
                assertEquals(seedA, table.getColumns().get(0).getCellData(0));
                assertEquals(seedB, table.getColumns().get(2).getCellData(0));
                assertEquals(seedA + " VS " + seedB, matchup.toString());
                assertEquals("", table.getColumns().get(1).getCellData(0));
                assertEquals("Upcoming", table.getColumns().get(3).getCellData(0));
                ((ui.gamelog.GameHistoryView)root).refresh(new Schedule());
                assertTrue(table.getItems().isEmpty());
                double windowFrameHeight = viewer.getHeight() - viewer.getScene().getHeight();
                double minimumSceneHeight = viewer.getMinHeight() - windowFrameHeight;
                root.resize(root.getLayoutBounds().getWidth(), minimumSceneHeight);
                root.layout();
                assertEquals("Empty logs keep six rows of space", sixRowHeight, table.getHeight(), 1);
                assertTrue("The paginator fits at the minimum window height",
                    pages.getBoundsInParent().getMaxY() <= minimumSceneHeight);
                assertTrue(pages.isDisabled());
                assertEquals("No Schedule", ((javafx.scene.control.Label)root.lookup("#historyRoundTitle")).getText());
            }
            finally
            {
                if(controller != null)
                {
                    Stage viewer = field(controller, "historyStage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }

    @Test public void removalCancellationDiscountedHistoryAndStandings() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                ArrayList<Player> roster = field(controller, "players");
                for(Player player : roster) player.updateStats(7, 3); // Prior retained statistics.
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                Schedule original = field(controller, "schedule");
                Game played = original.getGame(0);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertNotNull(played.getScoreA());
                Player departing = played.getWinner();
                TableView<Player> table = field(controller, "playersTableView");
                table.getSelectionModel().select(departing);
                assertFalse(button(controller, "removePlayerButton").isDisabled());

                spinner(controller, "player2Spinner").getValueFactory().setValue(1);
                closeActiveScoreWarning();
                button(controller, "removePlayerButton").fire();
                assertSame(original, field(controller, "schedule"));
                assertEquals(4, roster.size());
                assertEquals(Integer.valueOf(1), spinner(controller, "player2Spinner").getValue());
                spinner(controller, "player2Spinner").getValueFactory().setValue(0);
                int winsBefore = departing.getWins();
                Platform.runLater(() -> ((Button)activeDialog().lookupButton(ButtonType.CANCEL)).fire());
                button(controller, "removePlayerButton").fire();
                assertSame(original, field(controller, "schedule"));
                assertFalse(played.isDiscounted());
                assertEquals(winsBefore, departing.getWins());
                assertEquals(4, roster.size());

                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                Schedule rebuilt = field(controller, "schedule");
                assertNotSame(original, rebuilt);
                assertEquals(3, roster.size());
                assertFalse(roster.contains(departing));
                assertEquals(3, rebuilt.getPlayoffPlayerCount());
                assertEquals(Integer.valueOf(3), spinner(controller, "playersAdvancingSpinner").getValue());
                assertFalse(played.isDiscounted()); // Preview and commit never mutate old results.
                Game discounted = rebuilt.getGamesInRound(0).getFirst();
                assertTrue(discounted.isDiscounted());
                assertSame(played.getWinner(), discounted.getWinner());
                assertEquals(played.getScoreA(), discounted.getScoreA());
                assertEquals(0, rebuilt.getCountedGamesPlayed());
                for(Player player : roster)
                {
                    assertEquals(1, player.getGamesPlayed());
                    assertEquals(1, player.getWins());
                    assertEquals(7, player.statistics().ralliesWon());
                    assertEquals(3, player.statistics().ralliesLost());
                }
                // The strike through is drawn once the removal settles. Skip to its end to check the result.
                ((DiscountSweep)field(controller, "discountSweep")).finish();
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout();
                boolean rendered = false;
                for(var node : stage.getScene().getRoot().lookupAll(".list-cell"))
                    if(node instanceof ListCell<?> cell && cell.getItem() == discounted)
                    {
                        rendered = true;
                        assertEquals(0.4, cell.lookup(".schedule-row-content").getOpacity(), 0.01);
                        assertNull(cell.getTooltip());
                        assertTrue("One line strikes through the matchup", cell.lookup(".discount-strike").isVisible());
                        assertTrue(cell.lookupAll(".text").stream().noneMatch(text -> text instanceof Text t && t.isStrikethrough()));
                    }
                assertTrue("Discounted history is rendered", rendered);
                javafx.scene.control.Label counter = field(controller, "numGamesRemainingLabel");
                assertEquals(Integer.toString(rebuilt.getNumGamesRemaining()), counter.getText());
            }
            finally { stage.close(); }
        });
    }

    @Test public void aRoundRobinWaitsForAwardVictorsBeforeLocking() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 3, 2);
                startTournament(stage, controller);
                settleScoreboard();
                Button modify = button(controller, "generateScheduleButton");
                assertFalse("Modify is available during round robin play", modify.isDisabled());
                Schedule schedule = field(controller, "schedule");
                while(schedule.getNumGamesRemaining() > 0)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    if(schedule.getNumGamesRemaining() > 0) settleScoreboard();
                }
                assertFalse("Until the victors are awarded, playoffs can still be added", modify.isDisabled());
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                assertTrue("Once the victors are awarded, nothing can be modified", modify.isDisabled());
                invoke(controller, "editBracket");
                assertFalse("A stale press cannot reopen the settings", (boolean)field(controller, "editingBracket"));
                assertFalse(schedule.hasPlayoffs());
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                finishCeremony(stage, "podiumIntro");
            }
            finally { stage.close(); }
        });
    }

    @Test public void setupRosterChangesStartThePlayoffSettingsOver() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                Spinner<Integer> spots = spinner(controller, "playersAdvancingSpinner");
                CheckBox thirdPlace = field(controller, "thirdPlaceGameCheckBox");
                spots.getValueFactory().setValue(4);
                thirdPlace.setSelected(true);
                button(controller, "addPlayerButton").fire();
                assertEquals("Adding a player resets the playoff spots", Integer.valueOf(0), spots.getValue());
                assertFalse("and the third place game", thirdPlace.isSelected());
                assertEquals(Integer.valueOf(5), spinner(controller, "gamesEachSpinner").getValue());

                spots.getValueFactory().setValue(4);
                thirdPlace.setSelected(true);
                TableView<Player> table = field(controller, "playersTableView");
                table.getSelectionModel().selectLast();
                button(controller, "removePlayerButton").fire();
                assertEquals("Removing a player resets them too", Integer.valueOf(0), spots.getValue());
                assertFalse(thirdPlace.isSelected());
                assertEquals(Integer.valueOf(4), spinner(controller, "gamesEachSpinner").getValue());
            }
            finally { stage.close(); }
        });
    }

    @Test public void theThirdPlaceOptionFollowsTheSettingsAndRemembersItsTick() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                Spinner<Integer> spots = spinner(controller, "playersAdvancingSpinner");
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                CheckBox thirdPlace = field(controller, "thirdPlaceGameCheckBox");
                spots.getValueFactory().setValue(2);
                assertTrue("Three players have no fourth", thirdPlace.isDisabled());
                button(controller, "addPlayerButton").fire();
                spots.getValueFactory().setValue(2);
                assertFalse(thirdPlace.isDisabled());
                thirdPlace.setSelected(true);

                spots.increment();
                assertEquals(Integer.valueOf(3), spots.getValue());
                assertTrue("Three spots have no third place game", thirdPlace.isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNull(((Schedule)field(controller, "schedule")).getThirdPlaceGame());
                spots.increment();
                assertFalse(thirdPlace.isDisabled());
                assertTrue("The tick survives passing through three", thirdPlace.isSelected());

                spots.getValueFactory().setValue(2);
                gamesEach.getValueFactory().setValue(0);
                assertFalse("It is offered with no round robin too", thirdPlace.isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNotNull(((Schedule)field(controller, "schedule")).getThirdPlaceGame());
            }
            finally { stage.close(); }
        });
    }

    /** Plays four players straight from the round robin into a final, with or without a game for third. */
    @SuppressWarnings("unchecked")
    private static void playStraightToTheFinal(boolean thirdPlaceGame) throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                ((CheckBox)field(controller, "thirdPlaceGameCheckBox")).setSelected(thirdPlaceGame);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                finishPreliminaryGames(controller);
                Button endGame = button(controller, "endGameButton");
                endGame.fire();
                Schedule schedule = field(controller, "schedule");
                List<Player> players = List.copyOf((List<Player>)field(controller, "players"));
                for(int i = 0; i < 4; i++)
                    assertEquals("Only players with no games left are out", i >= 2 && !thirdPlaceGame, players.get(i).isEliminated());
                assertEquals("The standings award third at once", thirdPlaceGame ? 0 : 3, players.get(2).getPlacement());
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                if(thirdPlaceGame)
                {
                    assertSame(schedule.getThirdPlaceGame(), field(controller, "currentGame"));
                    spinner(controller, "player2Spinner").getValueFactory().setValue(11);
                    endGame.fire();
                    settleScoreboard();
                    assertEquals("Fourth can win third", 3, players.get(3).getPlacement());
                    assertTrue(players.get(2).isEliminated());
                }
                assertSame(schedule.getChampionshipGame(), field(controller, "currentGame"));
                assertEquals("Start Final", endGame.getText());
                endGame.fire();
                finishCeremony(stage, "finalIntro");
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                endGame.fire();
                assertEquals(1, players.get(0).getPlacement());
                assertEquals(2, players.get(1).getPlacement());
                assertEquals(3, players.get(thirdPlaceGame ? 3 : 2).getPlacement());
                assertEquals(0, schedule.getNumGamesRemaining());
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void withNoRoundRobinSeedsThreeAndFourPlayForThird() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                ((CheckBox)field(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                Schedule schedule = field(controller, "schedule");
                List<Player> players = List.copyOf((List<Player>)field(controller, "players"));
                for(Player player : players) assertFalse(player.isEliminated());
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                Game bronze = schedule.getThirdPlaceGame();
                assertSame(bronze, field(controller, "currentGame"));
                assertSame(players.get(2), bronze.getPlayerA());
                assertSame(players.get(3), bronze.getPlayerB());
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                settleScoreboard();
                assertEquals(3, players.get(2).getPlacement());
                assertSame(schedule.getChampionshipGame(), field(controller, "currentGame"));
                assertEquals("Start Final", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                finishCeremony(stage, "finalIntro");
                spinner(controller, "player2Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertEquals(1, players.get(1).getPlacement());
                assertEquals(2, players.get(0).getPlacement());
            }
            finally { stage.close(); }
        });
    }

    @Test public void twoSpotsAndAThirdPlaceGameSkipTheSemifinals() throws Exception
    {
        playStraightToTheFinal(true);
    }

    @Test public void twoSpotsWithoutAGameAwardThirdFromTheStandings() throws Exception
    {
        playStraightToTheFinal(false);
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
                ListView<Game> list = field(controller, "scheduleListView");
                Pagination pages = field(controller, "roundsPagination");
                Schedule schedule = field(controller, "schedule");
                ((ToggleButton)field(controller, "editScheduleToggle")).fire();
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
                assertSame(second, field(controller, "currentGame"));
            }
            finally { pressedCell = null; stage.close(); }
        });
    }

    /** Notes any time the games already on screen change places. */
    private static List<String> watchForReordering(javafx.collections.ObservableList<Game> rows, String where)
    {
        var jumps = new ArrayList<String>();
        var shown = new ArrayList<>(rows);
        rows.addListener((ListChangeListener<Game>)change -> {
            if(rows.size() == shown.size() && rows.containsAll(shown) && !rows.equals(shown))
                jumps.add(where + ": " + shown + " became " + rows);
            shown.clear();
            shown.addAll(rows);
        });
        return jumps;
    }

    @SuppressWarnings("unchecked")
    @Test public void playoffRoundsAreOrderedByRestBeforeTheyComeIntoView() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 8; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(1);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(8);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage log = field(controller, "historyStage");
                TableView<Game> logTable = (TableView<Game>)log.getScene().lookup("#gameHistoryTable");
                Pagination logPages = field(field(controller, "historyView"), "pages");
                startTournament(stage, controller);
                settleScoreboard();
                Schedule schedule = field(controller, "schedule");
                Pagination pages = field(controller, "roundsPagination");
                ListView<Game> list = field(controller, "scheduleListView");
                List<String> jumps = watchForReordering(list.getItems(), "Schedule");
                List<String> logJumps = watchForReordering(logTable.getItems(), "Game log");

                Game last = null;
                for(int round = 0; round < 2; round++)
                {
                    int next = round + 1;
                    for(int game = 0; game < 4; game++)
                    {
                        // Look ahead at the round that is about to be ordered.
                        if(game == 3)
                        {
                            pages.setCurrentPageIndex(next);
                            logPages.setCurrentPageIndex(next);
                            letAnimationRun(0.5);
                        }
                        last = field(controller, "currentGame");
                        spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                        button(controller, "endGameButton").fire();
                        if(game < 3) settleScoreboard();
                    }
                    if(round == 0)
                    {
                        settleScoreboard();
                        assertEquals("Seeds stay in bracket order until the playoffs start", List.of(1, 4, 2, 3),
                            schedule.getGamesInRound(next).stream().map(game -> game.getSlotA().getSeed()).toList());
                        pages.setCurrentPageIndex(next);
                        logPages.setCurrentPageIndex(next);
                        letAnimationRun(0.5);
                        button(controller, "endGameButton").fire(); // Start Playoffs.
                    }
                    assertEquals("The schedule goes back to the finished round", round, pages.getCurrentPageIndex());
                    assertEquals("and so does the game log", round, logPages.getCurrentPageIndex());
                    if(round == 0) skipAndContinuePlayoffIntro(stage, controller);
                    else continuePlayoffIntro(stage, skipPlayoffIntro(stage, controller));
                    settleScoreboard();
                    assertEquals("The next round comes into view", next, pages.getCurrentPageIndex());
                    assertEquals("already in its order", schedule.getGamesInRound(next), list.getItems());
                    Game first = schedule.getGamesInRound(next).getFirst();
                    Game finished = last;
                    java.util.function.Predicate<Game> rested = game -> java.util.stream.Stream.of(finished.getPlayerA(), finished.getPlayerB())
                        .noneMatch(player -> game.getPlayerA() == player || game.getPlayerB() == player);
                    assertTrue(schedule.getGamesInRound(next).stream().anyMatch(rested));
                    assertTrue("Nobody opens it straight after playing", rested.test(first));
                    assertSame(first, field(controller, "currentGame"));
                }
                assertEquals("No visible game changes places", List.of(), jumps);
                assertEquals(List.of(), logJumps);
            }
            finally { stage.close(); }
        });
    }

    @Test public void infoButtonsOpenTheirTopicsWithoutApplyingRosterChanges() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int index = 0; index < 4; index++) button(controller, "addPlayerButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(0.25);
                assertNull(stage.getScene().lookup("#statsInfoButton"));
                ((Button)stage.getScene().lookup("#gamesEachInfoButton")).fire();
                Stage mainInfo = openDatapad(stage);
                assertEquals("Round Robin", ((Label)mainInfo.getScene().lookup(".datapad-title")).getText());
                ImageView guide = (ImageView)mainInfo.getScene().lookup(".datapad-musician");
                Rectangle2D saxophone = new Rectangle2D(1024, 0, 512, 512);
                assertEquals(saxophone, guide.getViewport());
                assertTrue(mainInfo.getScene().getRoot().lookupAll(".datapad-subheading").stream().map(Label.class::cast)
                    .anyMatch(heading -> "Games Each".equals(heading.getText()) && heading.isVisible()));
                // Text between double asterisks is set in bold, and the markers themselves never show.
                var bold = mainInfo.getScene().getRoot().lookupAll(".datapad-strong").stream()
                    .map(node -> ((javafx.scene.text.Text)node).getText()).toList();
                assertTrue(bold.contains("A round is a stretch of play in which no matchup repeats."));
                assertTrue(mainInfo.getScene().getRoot().lookupAll(".datapad-text").stream()
                    .noneMatch(node -> ((javafx.scene.text.Text)node).getText().contains("*")));
                // The total games formula is set with a stacked fraction, and its variables are italic in the text too.
                var formula = mainInfo.getScene().getRoot().lookup(".datapad-formula");
                assertNotNull("The formula is set on its own line", formula);
                assertTrue("The fraction bar spans its parts", formula.lookup(".datapad-fraction-bar").getLayoutBounds().getWidth() > 8);
                assertTrue(mainInfo.getScene().getRoot().lookupAll(".datapad-variable").stream()
                    .anyMatch(node -> "pg".equals(((javafx.scene.text.Text)node).getText())));
                // Lines starting with a dash become bullets, and the dash itself never shows.
                ((Button)mainInfo.getScene().lookup(".datapad-home")).fire();
                letAnimationRun(0.45);
                mainInfo.getScene().getRoot().lookupAll(".datapad-topic").stream().map(Button.class::cast)
                    .filter(topic -> "Roster Changes".equals(topic.getText())).findFirst().orElseThrow().fire();
                letAnimationRun(0.45);
                assertEquals(10, mainInfo.getScene().getRoot().lookupAll(".datapad-bullet").size());
                assertTrue(mainInfo.getScene().getRoot().lookupAll(".datapad-text").stream()
                    .noneMatch(node -> ((javafx.scene.text.Text)node).getText().startsWith("- ")));
                // A link turns to the section it names, already scrolled down to it.
                var link = (javafx.scene.text.Text)mainInfo.getScene().getRoot().lookupAll(".datapad-link").stream()
                    .filter(node -> "Parity Rule".equals(((javafx.scene.text.Text)node).getText())).findFirst().orElseThrow();
                javafx.event.Event.fireEvent(link, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
                letAnimationRun(0.45);
                assertEquals("Round Robin", ((Label)mainInfo.getScene().lookup(".datapad-title")).getText());
                var scroller = (javafx.scene.control.ScrollPane)mainInfo.getScene().lookup(".datapad-scroll");
                assertTrue("The page opens at the linked section", scroller.getVvalue() > 0.3);
                var heading = mainInfo.getScene().getRoot().lookupAll(".datapad-subheading").stream().map(Label.class::cast)
                    .filter(label -> "The Parity Rule".equals(label.getText())).findFirst().orElseThrow();
                double viewportTop = scroller.localToScene(scroller.getLayoutBounds()).getMinY();
                double headingTop = heading.localToScene(heading.getLayoutBounds()).getMinY();
                assertTrue("The linked heading sits at the top of the screen, not cut off: " + (headingTop - viewportTop),
                    headingTop >= viewportTop - 1 && headingTop <= viewportTop + 30);
                // The link back to Fewer, Same, More does the same, unless the section is too near the end to reach the top.
                var back = (javafx.scene.text.Text)mainInfo.getScene().getRoot().lookupAll(".datapad-link").stream()
                    .filter(node -> "Fewer, Same, More".equals(((javafx.scene.text.Text)node).getText())).findFirst().orElseThrow();
                javafx.event.Event.fireEvent(back, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
                letAnimationRun(0.45);
                assertEquals("Roster Changes", ((Label)mainInfo.getScene().lookup(".datapad-title")).getText());
                var choices = mainInfo.getScene().getRoot().lookupAll(".datapad-subheading").stream().map(Label.class::cast)
                    .filter(label -> "Fewer, Same, More".equals(label.getText())).findFirst().orElseThrow();
                double choicesTop = choices.localToScene(choices.getLayoutBounds()).getMinY();
                assertTrue("The Fewer, Same, More heading is not cut off: " + (choicesTop - viewportTop),
                    choicesTop >= viewportTop - 1 && (choicesTop <= viewportTop + 30 || scroller.getVvalue() == 1));
                ((Button)mainInfo.getScene().lookup(".datapad-home")).fire();
                letAnimationRun(0.45);
                assertEquals(4, mainInfo.getScene().getRoot().lookupAll(".datapad-topic").size());
                assertEquals("The bassist guides the index", new Rectangle2D(0, 0, 512, 512), guide.getViewport());
                assertEquals(1, guide.getOpacity(), 1e-9);
                assertEquals(0, guide.getTranslateX(), 1e-9);
                mainInfo.getScene().getRoot().lookupAll(".datapad-topic").stream().map(Button.class::cast)
                    .filter(topic -> "Playoffs".equals(topic.getText())).findFirst().orElseThrow().fire();
                letAnimationRun(0.45);
                assertEquals("Playoffs", ((Label)mainInfo.getScene().lookup(".datapad-title")).getText());
                assertEquals("Each page brings its own guide", new Rectangle2D(1024, 512, 512, 512), guide.getViewport());
                ((Button)stage.getScene().lookup("#playoffSpotsInfoButton")).fire();
                assertSame(mainInfo, openDatapad(stage));
                assertEquals(new Rectangle2D(1024, 512, 512, 512), guide.getViewport());
                ((Button)stage.getScene().lookup("#scoringInfoButton")).fire();
                letAnimationRun(0.45);
                assertEquals("Scoring", ((Label)mainInfo.getScene().lookup(".datapad-title")).getText());

                startTournament(stage, controller);
                Schedule original = field(controller, "schedule");
                TableView<Player> players = field(controller, "playersTableView");
                players.getSelectionModel().selectFirst();
                for(String buttonName : List.of("addPlayerButton", "removePlayerButton"))
                {
                    var checkDialog = new FutureTask<Void>(() ->
                    {
                        DialogPane pane = activeDialog();
                        Stage dialog = (Stage)pane.getScene().getWindow();
                        try
                        {
                            for(int step = 0; step < 60 && dialog.getOpacity() < 1; step++) letAnimationRun(0.05);
                            ToggleButton choice = pane.lookupAll(".length-option").stream().map(ToggleButton.class::cast)
                                .filter(ToggleButton::isSelected).findFirst().orElseThrow();
                            Button info = (Button)pane.lookup("#rosterChangesInfoButton");
                            assertNotNull(info);
                            assertEquals(23, info.getPrefWidth(), 0);
                            info.fire();
                            Stage roster = openDatapad(dialog);
                            assertEquals("Roster Changes", ((Label)roster.getScene().lookup(".datapad-title")).getText());
                            ImageView rosterGuide = (ImageView)roster.getScene().lookup(".datapad-musician");
                            assertEquals(new Rectangle2D(512, 512, 512, 512), rosterGuide.getViewport());
                            assertFalse("The main screen datapad closes when the dialog opens its own help", mainInfo.isShowing());
                            Event.fireEvent(roster, new WindowEvent(roster, WindowEvent.WINDOW_CLOSE_REQUEST));
                            for(int step = 0; step < 60 && roster.isShowing(); step++) letAnimationRun(0.05);
                            assertFalse(roster.isShowing());
                            assertTrue(dialog.isShowing());
                            assertTrue(choice.isSelected());
                        }
                        finally { ((Button)pane.lookupButton(ButtonType.CANCEL)).fire(); }
                    }, null);
                    Platform.runLater(checkDialog);
                    button(controller, buttonName).fire();
                    assertTrue("Expected a roster confirmation for " + buttonName, checkDialog.isDone());
                    try { checkDialog.get(); }
                    catch(Exception failure) { throw new AssertionError(failure); }
                    assertSame(original, field(controller, "schedule"));
                    assertEquals(4, players.getItems().size());
                }

                // Adjusting Games Each during schedule Modify opens the Round Robin page at its last section.
                button(controller, "generateScheduleButton").fire();
                var checkAdjust = new FutureTask<Void>(() ->
                {
                    DialogPane pane = activeDialog();
                    Stage dialog = (Stage)pane.getScene().getWindow();
                    try
                    {
                        for(int step = 0; step < 60 && dialog.getOpacity() < 1; step++) letAnimationRun(0.05);
                        ((Button)pane.lookup("#adjustGamesEachInfoButton")).fire();
                        Stage help = openDatapad(dialog);
                        letAnimationRun(0.5);
                        assertEquals("Round Robin", ((Label)help.getScene().lookup(".datapad-title")).getText());
                        assertEquals(new Rectangle2D(1024, 0, 512, 512),
                            ((ImageView)help.getScene().lookup(".datapad-musician")).getViewport());
                        var helpScroll = (javafx.scene.control.ScrollPane)help.getScene().lookup(".datapad-scroll");
                        var section = help.getScene().getRoot().lookupAll(".datapad-subheading").stream().map(Label.class::cast)
                            .filter(label -> "Changing Games Each".equals(label.getText())).findFirst().orElseThrow();
                        var view = helpScroll.localToScene(helpScroll.getLayoutBounds());
                        double top = section.localToScene(section.getLayoutBounds()).getMinY();
                        assertTrue("The Changing Games Each heading is in view: " + (top - view.getMinY()),
                            top >= view.getMinY() - 1 && top < view.getMaxY() - 20);
                        Event.fireEvent(help, new WindowEvent(help, WindowEvent.WINDOW_CLOSE_REQUEST));
                        for(int step = 0; step < 60 && help.isShowing(); step++) letAnimationRun(0.05);
                    }
                    finally { ((Button)pane.lookupButton(ButtonType.CANCEL)).fire(); }
                }, null);
                Platform.runLater(checkAdjust);
                invoke(controller, "showGamesEachAdjustment");
                assertTrue("Expected the Adjust Games Each dialog", checkAdjust.isDone());
                try { checkAdjust.get(); }
                catch(Exception failure) { throw new AssertionError(failure); }
            }
            finally { stage.close(); }
        });
    }

    /** Finds an Info window owned by the main screen or by the active dialog. */
    private static Stage openDatapad(Window owner)
    {
        Stage datapad = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
            .filter(window -> window.getOwner() == owner && "Info".equals(window.getTitle())).findFirst().orElseThrow();
        for(int step = 0; step < 80 && datapad.getOpacity() < 1; step++) letAnimationRun(0.05);
        assertEquals(1, datapad.getOpacity(), 0);
        return datapad;
    }

    @Test public void repeatedRemovalStopsAtTwoPlayersAndAddingStillWorks() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                TableView<Player> table = field(controller, "playersTableView");
                for(int i = 0; i < 2; i++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    table.getSelectionModel().selectLast();
                    confirmRemoval("longer");
                    button(controller, "removePlayerButton").fire();
                }
                table.getSelectionModel().selectFirst();
                assertEquals(2, table.getItems().size());
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-longer")).setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "addPlayerButton").fire();
                assertEquals(3, table.getItems().size());
                assertEquals("Player 3", table.getSelectionModel().getSelectedItem().getName());
                table.getSelectionModel().selectFirst();
                assertFalse(button(controller, "removePlayerButton").isDisabled());
            }
            finally { stage.close(); }
        });
    }

    @Test public void unavailableChoicesStayVisibleAndTotalsIncludePlayoffs() throws Exception
    {
        onFxThread(() ->
        {
            var options = new ScheduleFeasibility.Options(OptionalInt.empty(), OptionalInt.empty(), OptionalInt.of(4));
            AddPlayerDialog dialog = new AddPlayerDialog(options, 3, 9, 3, 5);
            dialog.show();
            try
            {
                DialogPane pane = dialog.getDialogPane();
                javafx.scene.control.Label header = (javafx.scene.control.Label)pane.lookup(".header-panel .label");
                assertTrue("Header text must be visibly larger than the option text", header.getFont().getSize() >= 28);
                for(String id : new String[] {"length-shorter", "length-same"})
                {
                    ToggleButton card = (ToggleButton)pane.lookup("#" + id);
                    assertTrue(card.isVisible());
                    assertTrue(card.isDisabled());
                    assertEquals(0.4, card.getOpacity(), 0.01);
                }
                ToggleButton higher = (ToggleButton)pane.lookup("#length-longer");
                ToggleButton same = (ToggleButton)pane.lookup("#length-same");
                assertEquals("Same: No Valid Schedules", same.getAccessibleText());
                assertFalse(same.getAccessibleText().contains("Remaining Games"));
                assertTrue(higher.isSelected());
                assertTrue(higher.getAccessibleText().contains("16 Remaining Games"));
                ((Button)pane.lookupButton(ButtonType.CANCEL)).fire();
                assertNull(dialog.getResult());
            }
            finally { dialog.close(); }
        });
    }

    @Test public void cancelIsAtomicAndConfirmAddsOnePlayerWithoutLosingResults() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                Schedule previous = field(controller, "schedule");
                Game completed = previous.getGame(0);
                Game current = field(controller, "currentGame");
                Platform.runLater(() -> ((Button)activeDialog().lookupButton(ButtonType.CANCEL)).fire());
                button(controller, "addPlayerButton").fire();
                assertSame(previous, field(controller, "schedule"));
                assertSame(current, field(controller, "currentGame"));
                assertEquals(4, ((ArrayList<?>)field(controller, "players")).size());
                assertEquals(Integer.valueOf(0), spinner(controller, "player1Spinner").getValue());
                for(int[] score : new int[][] {{3, 0}, {0, 4}, {2, 2}})
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(score[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(score[1]);
                    ArrayList<Player> rosterBefore = field(controller, "players");
                    var coloursBefore = rosterBefore.stream().map(Player::getColour).toList();
                    closeActiveScoreWarning();
                    button(controller, "addPlayerButton").fire();
                    assertSame(previous, field(controller, "schedule"));
                    assertSame(current, field(controller, "currentGame"));
                    assertEquals(4, ((ArrayList<?>)field(controller, "players")).size());
                    ArrayList<Player> rosterAfter = field(controller, "players");
                    assertEquals(coloursBefore, rosterAfter.stream().map(Player::getColour).toList());
                    assertEquals(Integer.valueOf(score[0]), spinner(controller, "player1Spinner").getValue());
                    assertEquals(Integer.valueOf(score[1]), spinner(controller, "player2Spinner").getValue());
                }
                spinner(controller, "player1Spinner").getValueFactory().setValue(0);
                spinner(controller, "player2Spinner").getValueFactory().setValue(0);
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "addPlayerButton").fire();
                Schedule rebuilt = field(controller, "schedule");
                assertNotSame(previous, rebuilt);
                assertEquals(5, ((ArrayList<?>)field(controller, "players")).size());
                assertSame(completed, rebuilt.getGame(0));
                assertNotNull(completed.getWinner());
                assertEquals(1, completed.getWinner().getWins());
                assertEquals(Integer.valueOf(2), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(0), spinner(controller, "player1Spinner").getValue());
                assertFalse(((Game)field(controller, "currentGame")).getPlayed());

                // Roster changes are separate from the schedule-edit draft.
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                AddPlayerUiTest.<TableView<Player>>field(controller, "playersTableView").getSelectionModel().selectFirst();
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                button(controller, "addPlayerButton").fire();
                button(controller, "removePlayerButton").fire();
                assertEquals(5, ((ArrayList<?>)field(controller, "players")).size());
                assertEquals(Boolean.TRUE, field(controller, "editingBracket"));
                assertEquals(0, ((Schedule)field(controller, "schedule")).getPlayoffPlayerCount());
                assertEquals(Integer.valueOf(2), spinner(controller, "playersAdvancingSpinner").getValue());
                button(controller, "generateScheduleButton").fire();
                assertEquals(2, ((Schedule)field(controller, "schedule")).getPlayoffPlayerCount());
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                AddPlayerUiTest.<TableView<Player>>field(controller, "playersTableView").getSelectionModel().selectFirst();
                assertFalse(button(controller, "removePlayerButton").isDisabled());
            }
            finally { stage.close(); }
        });
    }

    @Test public void addIsDisabledAfterRoundRobinTrophiesAreAwarded() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                for(int i = 0; i < 4; i++)
                {
                    assertFalse(button(controller, "addPlayerButton").isDisabled());
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                Schedule completed = field(controller, "schedule");
                assertEquals(0, completed.getNumGamesRemaining());
                assertFalse(completed.hasPlayoffs());
                assertFalse("The roster stays open until the victors are awarded", button(controller, "addPlayerButton").isDisabled());
                button(controller, "endGameButton").fire(); // Award Victors.
                ArrayList<Player> roster = field(controller, "players");
                assertTrue(roster.stream().anyMatch(player -> player.getPlacement() == 1));
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                AddPlayerUiTest.<TableView<Player>>field(controller, "playersTableView").getSelectionModel().selectFirst();
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                button(controller, "addPlayerButton").fire();
                assertSame(completed, field(controller, "schedule"));
                assertEquals(4, roster.size());
                assertTrue(roster.stream().anyMatch(player -> player.getPlacement() == 1));
            }
            finally { stage.close(); }
        });
    }

    @Test public void addIsDisabledAsSoonAsPlayoffsStart() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                for(int i = 0; i < 4; i++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                javafx.scene.control.Pagination pages = field(controller, "roundsPagination");
                assertEquals(0, pages.getCurrentPageIndex());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                assertTrue(spinner(controller, "player2Spinner").isDisabled());
                assertEquals("", ((javafx.scene.control.Label)field(controller, "player1ScoreLabel")).getText());
                assertEquals("", ((javafx.scene.control.Label)field(controller, "player2ScoreLabel")).getText());
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                AddPlayerUiTest.<TableView<Player>>field(controller, "playersTableView").getSelectionModel().selectFirst();
                assertFalse(button(controller, "removePlayerButton").isDisabled());
                assertFalse(button(controller, "generateScheduleButton").isDisabled());
                stage.getScene().getRoot().applyCss();
                assertTrue(button(controller, "endGameButton").getFont().getSize() < 24);
                button(controller, "endGameButton").fire();
                assertTrue(((Schedule)field(controller, "schedule")).playoffsStarted());
                skipAndContinuePlayoffIntro(stage, controller);
                assertEquals(1, pages.getCurrentPageIndex());
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                assertTrue(button(controller, "generateScheduleButton").isDisabled());
                assertEquals("Start Final", button(controller, "endGameButton").getText());
                assertFalse(button(controller, "endGameButton").isDisabled());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                assertTrue(spinner(controller, "player2Spinner").isDisabled());
                assertNull(showingIntro(stage, "finalIntro"));
            }
            finally { stage.close(); }
        });
    }

    private static void finishPreliminaryGames(MainController controller)
    {
        int guard = 0;
        while(!((Game)field(controller, "currentGame")).isPlayoff())
        {
            assertTrue("Finite preliminary schedule", guard++ < 100);
            spinner(controller, "player1Spinner").getValueFactory().setValue(11);
            button(controller, "endGameButton").fire();
        }
        assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
        assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
    }

    @Test public void playoffPauseSupportsRosterChangesAndReplacingOrRemovingBracket() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                finishPreliminaryGames(controller);
                button(controller, "generateScheduleButton").fire();
                assertTrue(button(controller, "endGameButton").isDisabled());
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(3);
                button(controller, "generateScheduleButton").fire();
                assertEquals(3, ((Schedule)field(controller, "schedule")).getPlayoffPlayerCount());
                assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
                Game pending = field(controller, "currentGame");
                java.util.concurrent.atomic.AtomicInteger index = field(controller, "currentGameIndex");
                assertSame(pending, ((Schedule)field(controller, "schedule")).getGame(index.get()));

                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-longer")).setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "addPlayerButton").fire();
                assertEquals("End Game", button(controller, "endGameButton").getText());
                finishPreliminaryGames(controller);
                TableView<Player> table = field(controller, "playersTableView");
                table.getSelectionModel().selectLast();
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                finishPreliminaryGames(controller);

                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(0);
                button(controller, "generateScheduleButton").fire();
                assertNull(field(controller, "currentGame"));
                // Without playoffs the finished round robin waits for Award Victors, so playoffs can still be added.
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                assertFalse(button(controller, "endGameButton").isDisabled());
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                assertFalse(((Schedule)field(controller, "schedule")).playoffsStarted());
                button(controller, "endGameButton").fire();
                assertTrue(((Schedule)field(controller, "schedule")).playoffsStarted());
                skipAndContinuePlayoffIntro(stage, controller);
                assertTrue(((Game)field(controller, "currentGame")).isReady());
            }
            finally { stage.close(); }
        });
    }
}
