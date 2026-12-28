package ui.main;

import static org.junit.Assert.*;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.animation.PauseTransition;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import model.Game;
import model.Player;
import model.Schedule;
import model.Tournament;
import org.junit.Assume;
import org.junit.BeforeClass;

/** Shared steps for the live tests of the main screen, which need a desktop: run them with -Dtournament.uiTests=true. */
abstract class MainScreenTest
{
    private static boolean toolkitStarted;

    /** The toolkit can only start once, so every test class in the same run shares it. */
    @BeforeClass public static void startToolkit() throws Exception
    {
        Assume.assumeTrue("Enable with -Dtournament.uiTests=true", Boolean.getBoolean("tournament.uiTests"));
        if(toolkitStarted) return;
        CountDownLatch started = new CountDownLatch(1);
        Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        assertTrue(started.await(10, TimeUnit.SECONDS));
        toolkitStarted = true;
    }

    static void onFxThread(Runnable action) throws Exception
    {
        onFxThread(20, action);
    }

    static void onFxThread(long timeoutSeconds, Runnable action) throws Exception
    {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(timeoutSeconds, TimeUnit.SECONDS);
    }

    static void letAnimationRun(double seconds)
    {
        Object loop = new Object();
        PauseTransition pause = new PauseTransition(Duration.seconds(seconds));
        pause.setOnFinished(event -> Platform.runLater(() -> Platform.exitNestedEventLoop(loop, null)));
        pause.play();
        Platform.enterNestedEventLoop(loop);
    }

    @SuppressWarnings("unchecked")
    static <T> T field(Object controller, String name)
    {
        try
        {
            Field field = controller.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T)field.get(controller);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static MainController main(Stage stage)
    {
        try
        {
            FXMLLoader loader = new FXMLLoader(MainScreenTest.class.getResource("/fxml/main-view.fxml"));
            Parent root = loader.load();
            stage.setScene(new Scene(root, 1400, 900));
            stage.show();
            activeController = loader.getController();
            return activeController;
        }
        catch(Exception exception) { throw new AssertionError(exception); }
    }

    /** Gives the area inside a window's frame the size it has when maximized on a certain screen. */
    static void resize(Stage stage, double width, double height)
    {
        stage.setWidth(width + stage.getWidth() - stage.getScene().getWidth());
        stage.setHeight(height + stage.getHeight() - stage.getScene().getHeight());
        letAnimationRun(0.3);
        assertEquals(width, stage.getScene().getWidth(), 1);
        assertEquals(height, stage.getScene().getHeight(), 1);
    }

    /** Finds a control on the main screen by the id it has in the layout. */
    @SuppressWarnings("unchecked")
    static <T> T node(MainController controller, String id)
    {
        Node found = ((Parent)field(controller, "root")).lookup("#" + id);
        assertNotNull("The main screen has " + id, found);
        return (T)found;
    }

    /** One of the working parts behind the main screen, such as an animation or a window, by its path there. */
    static <T> T part(MainController controller, String path)
    {
        Object at = screen(controller);
        for(String step : path.split("\\.")) at = field(at, step);
        return MainScreenTest.<T>uncheck(at);
    }

    @SuppressWarnings("unchecked")
    private static <T> T uncheck(Object value) { return (T)value; }

    static Button button(MainController controller, String id) { return node(controller, id); }
    static Spinner<Integer> spinner(MainController controller, String id) { return node(controller, id); }

    static TournamentScreen screen(MainController controller) { return field(controller, "screen"); }
    static ScheduleEditor scheduleEditor(MainController controller) { return field(controller, "scheduleEditor"); }
    static Tournament tournament(MainController controller) { return field(controller, "tournament"); }
    static Schedule schedule(MainController controller) { return tournament(controller).getSchedule(); }
    static Game currentGame(MainController controller) { return tournament(controller).getCurrentGame(); }
    static List<Player> players(MainController controller) { return tournament(controller).getPlayers(); }
    static boolean editing(MainController controller) { return screen(controller).isEditing(); }
    static int currentGameIndex(MainController controller) { return tournament(controller).getCurrentGameIndex(); }

    /** Commits a new name the way the players table does. */
    static void commitName(MainController controller, javafx.scene.control.TableColumn.CellEditEvent<Player, String> commit)
    {
        call(part(controller, "standings"), "onNameEditCommit",
            new Class<?>[] {javafx.scene.control.TableColumn.CellEditEvent.class}, commit);
    }

    /** Drops a game in a new place the way the schedule does. */
    static void moveGame(MainController controller, int oldIndex, int newIndex)
    {
        TournamentFlow flow = field(controller, "flow");
        flow.moveGame(oldIndex, newIndex);
    }

    private static void call(Object target, String method, Class<?>[] types, Object... arguments)
    {
        try
        {
            var handler = target.getClass().getDeclaredMethod(method, types);
            handler.setAccessible(true);
            handler.invoke(target, arguments);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static MainController activeController;

    /** Skips the short scoreboard transition so a waiting cutscene opens right away. */
    static void settleScoreboard()
    {
        if(activeController == null) return;
        try
        {
            Object transition = part(activeController, "scoreboard.transition");
            var finish = transition.getClass().getDeclaredMethod("finish");
            finish.setAccessible(true);
            finish.invoke(transition);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static boolean scoreboardPlaying(MainController controller)
    {
        try
        {
            Object transition = part(controller, "scoreboard.transition");
            var playing = transition.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(transition);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static Stage showingIntro(Stage owner, String rootId)
    {
        settleScoreboard();
        return openIntro(owner, rootId);
    }

    static Stage openIntro(Stage owner, String rootId)
    {
        return Window.getWindows().stream()
            .filter(Stage.class::isInstance)
            .map(Stage.class::cast)
            .filter(window -> window.isShowing() && window.getOwner() == owner
                && window.getScene() != null && rootId.equals(window.getScene().getRoot().getId()))
            .findFirst().orElse(null);
    }

    static void finishOpeningIntro(Stage owner)
    {
        finishCeremony(owner, "openingIntro");
    }

    static void finishCeremony(Stage owner, String rootId)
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
    static void continueCeremony(Stage intro, Button continueButton)
    {
        continueButton.fire();
        if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
            assertTrue("The cutscene remains open during its closing sweep", intro.isShowing());
        for(int step = 0; step < 60 && intro.isShowing(); step++) letAnimationRun(0.05);
        assertFalse(intro.isShowing());
    }

    static void startTournament(Stage owner, MainController controller)
    {
        button(controller, "startEndTournamentButton").fire();
        finishOpeningIntro(owner);
    }

    static Stage skipPlayoffIntro(Stage owner, MainController controller)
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

    static void continuePlayoffIntro(Stage owner, Stage intro)
    {
        continueCeremony(intro, (Button)intro.getScene().lookup("#continuePlayoffIntro"));
        assertNull(showingIntro(owner, "playoffIntro"));
    }

    static void skipAndContinuePlayoffIntro(Stage owner, MainController controller)
    {
        Stage intro = skipPlayoffIntro(owner, controller);
        Schedule schedule = schedule(controller);
        List<Player> roster = players(controller);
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

    static DialogPane activeDialog()
    {
        for(Window window : Window.getWindows())
            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane)
                return pane;
        throw new AssertionError("Expected add-player dialog");
    }

    static void confirmRemoval(String option)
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

    static void answerNextDialog(ButtonBar.ButtonData data)
    {
        Platform.runLater(() ->
        {
            DialogPane pane = activeDialog();
            ButtonType answer = pane.getButtonTypes().stream().filter(b -> b.getButtonData() == data).findFirst().orElseThrow();
            ((Button)pane.lookupButton(answer)).fire();
        });
    }

    static ListView<Game> dragSchedule(MainController controller, int players, int gamesEach)
    {
        for(int i = 0; i < players; i++) button(controller, "addPlayerButton").fire();
        spinner(controller, "gamesEachSpinner").getValueFactory().setValue(gamesEach);
        button(controller, "generateScheduleButton").fire();
        Object reveal = part(controller, "schedule.reveal");
        try
        {
            var playing = reveal.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            for(int wait = 0; wait < 120 && (boolean)playing.invoke(reveal); wait++) letAnimationRun(0.05);
            assertFalse("The reveal should finish before dragging", (boolean)playing.invoke(reveal));
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
        letAnimationRun(0.05);
        return node(controller, "scheduleListView");
    }

    static Parent root(Stage stage) { return stage.getScene().getRoot(); }

    static boolean awardPlaying(MainController controller)
    {
        try
        {
            Object award = part(controller, "standings.award");
            var playing = award.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(award);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static java.util.Map<Player, Double> standingDelays(MainController controller)
    {
        Object award = part(controller, "standings.award");
        return new java.util.IdentityHashMap<>(MainScreenTest.<java.util.Map<Player, Double>>field(award, "delays"));
    }

    static boolean reorderPlaying(MainController controller)
    {
        try
        {
            Object reorder = part(controller, "standings.reorder");
            var playing = reorder.getClass().getDeclaredMethod("isPlaying");
            playing.setAccessible(true);
            return (boolean)playing.invoke(reorder);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static long ghosts(Spinner<Integer> spinner)
    {
        return spinner.getParent().getChildrenUnmodifiable().stream()
            .filter(node -> node instanceof Text && !node.isManaged()).count();
    }

    /** Presses and releases one of the spinner's arrows the way the user would. */
    static void step(Spinner<?> spinner, boolean up)
    {
        Node arrow = spinner.lookup(up ? ".increment-arrow-button" : ".decrement-arrow-button");
        assertNotNull(arrow);
        for(javafx.event.EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED))
            javafx.event.Event.fireEvent(arrow, new MouseEvent(type, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null));
    }

    static Text textOf(javafx.scene.control.Labeled labeled)
    {
        return (Text)labeled.getChildrenUnmodifiable().stream().filter(Text.class::isInstance).reduce((a, b) -> b).orElseThrow();
    }

    static Object invoke(Object target, String method)
    {
        try
        {
            var call = target.getClass().getDeclaredMethod(method);
            call.setAccessible(true);
            return call.invoke(target);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    static void finishPreliminaryGames(MainController controller)
    {
        int guard = 0;
        while(!((Game)currentGame(controller)).isPlayoff())
        {
            assertTrue("Finite preliminary schedule", guard++ < 100);
            spinner(controller, "player1Spinner").getValueFactory().setValue(11);
            button(controller, "endGameButton").fire();
        }
        assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
        assertFalse(schedule(controller).playoffsStarted());
    }
}
