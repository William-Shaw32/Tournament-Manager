package ui.main;

import static org.junit.Assert.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.Test;
import ui.update.UpdateButton;
import update.TestSite;
import update.Updater;
import update.Version;

/** The button that offers a new version, the room the schedule makes for it, and what pressing it does. */
public class UpdateUiTest extends MainScreenTest
{
    private static final String WARNING = "The app will restart, and your players and schedule won't be saved.";

    /** A main screen for version 1.0.0 that looks for updates on a stand-in site. */
    private static final class Trial implements AutoCloseable
    {
        final TestSite site;
        final Stage stage = new Stage();
        final MainController controller;
        final UpdateButton button;
        final List<Path> installed = new ArrayList<>();
        /** Whether Windows refuses to run the installer. */
        boolean refuseInstaller;
        int closed;

        Trial(String newest) throws Exception { this(newest, null); }

        /** @param log Where to keep a log, or null for none */
        Trial(String newest, Path log) throws Exception
        {
            site = new TestSite(newest);
            Updater updater = log != null ? site.impatientUpdater(log)
                : new Updater(site.address(), Version.parse("1.0.0"), installer -> {
                    if(refuseInstaller) throw new IOException("Blocked");
                    installed.add(installer);
                });
            FXMLLoader loader = new FXMLLoader(MainScreenTest.class.getResource("/fxml/main-view.fxml"));
            loader.setControllerFactory(type -> {
                if(type == MainController.class) return new MainController(updater, () -> closed++);
                try { return type.getDeclaredConstructor().newInstance(); }
                catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
            });
            Parent root = loader.load();
            controller = loader.getController();
            activeController = controller;
            stage.setScene(new Scene(root, 1400, 820));
            stage.show();
            button = node(controller, "updateButton");
        }

        void addPlayers(int count)
        {
            for(int i = 0; i < count; i++) button(controller, "addPlayerButton").fire();
        }

        ListView<?> list() { return node(controller, "scheduleListView"); }

        /** How far the schedule's page buttons are above the update button. */
        double gap() { return top(button) - bottom(node(controller, "roundsPagination")); }

        double spaceBelowSchedule() { return stage.getScene().getHeight() - bottom(node(controller, "roundsPagination")); }

        @Override public void close()
        {
            stage.close();
            site.close();
        }
    }

    private interface Steps
    {
        void run(Trial trial) throws Exception;
    }

    private static void with(String newest, Steps steps) throws Exception
    {
        onFxThread(45, () ->
        {
            try(Trial trial = new Trial(newest)) { steps.run(trial); }
            catch(Exception exception) { throw new AssertionError(exception); }
        });
    }

    private static double top(Node node) { return bounds(node).getMinY(); }
    private static double bottom(Node node) { return bounds(node).getMaxY(); }
    private static Bounds bounds(Node node) { return node.localToScene(node.getLayoutBounds()); }

    private static void await(String what, BooleanSupplier reached)
    {
        for(int step = 0; step < 200 && !reached.getAsBoolean(); step++) letAnimationRun(0.05);
        assertTrue(what, reached.getAsBoolean());
    }

    private static void awaitButton(Trial trial)
    {
        await("The button appears", () -> trial.button.isVisible() && trial.button.getOpacity() == 1);
    }

    private static DialogPane openDialog()
    {
        for(Window window : Window.getWindows())
            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane)
                return pane;
        return null;
    }

    /**
     * Answers the next dialogs in turn as each one opens, including those that open by themselves
     * @return What each of them said, once it has been answered
     */
    private static List<String> answer(ButtonBar.ButtonData... answers)
    {
        List<String> said = new ArrayList<>();
        DialogPane[] last = {null};
        Timeline watch = new Timeline();
        watch.setCycleCount(Animation.INDEFINITE);
        watch.getKeyFrames().add(new KeyFrame(Duration.millis(50), event -> {
            DialogPane open = openDialog();
            if(open == null || open == last[0]) return;
            last[0] = open;
            ButtonBar.ButtonData answer = answers[said.size()];
            said.add(open.getContentText());
            if(said.size() == answers.length) watch.stop();
            Platform.runLater(() -> ((Button)open.lookupButton(open.getButtonTypes().stream()
                .filter(type -> type.getButtonData() == answer).findFirst().orElseThrow())).fire());
        }));
        watch.play();
        return said;
    }

    private static void awaitOffer(Trial trial)
    {
        await("The update is offered again", () -> openDialog() == null && !trial.button.isDisabled());
        assertEquals("Update Available", trial.button.getAccessibleText());
    }

    @Test public void theScreenIsUnchangedWhenThereIsNothingNewer() throws Exception
    {
        with("1.0.0", trial -> {
            await("The site is asked", () -> !trial.site.requests.isEmpty());
            letAnimationRun(0.5);
            assertFalse(trial.button.isVisible());
            trial.addPlayers(24);
            button(trial.controller, "generateScheduleButton").fire();
            letAnimationRun(2.5);
            assertTrue("The schedule uses the whole height", trial.spaceBelowSchedule() < 30);
        });
    }

    @Test public void theScheduleStopsAboveTheButtonAndTakesTheRoomWhenATournamentStarts() throws Exception
    {
        with("1.0.1", trial -> {
            awaitButton(trial);
            assertEquals("Update Available", trial.button.getAccessibleText());
            assertTrue("The button stays small", trial.button.getHeight() < 40);
            trial.addPlayers(24);
            button(trial.controller, "generateScheduleButton").fire();
            letAnimationRun(2.5);
            assertTrue("The schedule is long enough to need the room", trial.list().getItems().size() * 36 > trial.list().getHeight());
            assertTrue("The schedule stops above the button, not at " + trial.gap(), trial.gap() >= 4);
            assertTrue("The gap stays small, not " + trial.gap(), trial.gap() < 40);
            double before = trial.list().getHeight();

            button(trial.controller, "startEndTournamentButton").fire();
            await("The button fades", () -> !trial.button.isVisible());
            finishOpeningIntro(trial.stage);
            letAnimationRun(0.6);
            assertTrue("The schedule grows", trial.list().getHeight() > before + 30);
            assertTrue(trial.spaceBelowSchedule() < 30);

            // Ending early asks once, then asks about the stats.
            answer(ButtonBar.ButtonData.YES, ButtonBar.ButtonData.YES);
            button(trial.controller, "startEndTournamentButton").fire();
            awaitButton(trial);
            letAnimationRun(1.5);
            assertTrue(trial.gap() >= 4);
        });
    }

    private static void awaitLogged(Path log, String pattern)
    {
        await("The log ends with " + pattern, () -> {
            try { return Files.exists(log) && Files.readAllLines(log).getLast().matches(".*  " + pattern); }
            catch(IOException problem) { throw new AssertionError(problem); }
        });
    }

    @Test public void theLogSaysWhereTheButtonIs() throws Exception
    {
        Path log = Files.createTempDirectory("update-log-test").resolve("updates.log");
        onFxThread(45, () -> {
            try(Trial trial = new Trial("1.0.1", log))
            {
                awaitLogged(log, "The button is showing from \\d+,\\d+ to 13\\d\\d,8\\d\\d in a window of 1400 by 820, scaled \\d+%");
                trial.addPlayers(4);
                button(trial.controller, "generateScheduleButton").fire();
                startTournament(trial.stage, trial.controller);
                awaitLogged(log, "The button hides during a tournament");
            }
            catch(Exception problem) { throw new AssertionError(problem); }
        });
        assertEquals("Only what changed is noted", 3, Files.readAllLines(log).size());
        Files.delete(log);
        Files.delete(log.getParent());
    }

    @Test public void onASmallLaptopTheButtonStaysOffThePageButtons() throws Exception
    {
        with("1.0.1", trial -> {
            // The button is already there as the window shrinks, which once left the list endlessly resizing itself.
            awaitButton(trial);
            letAnimationRun(0.3);
            resize(trial.stage, 1280, 649);
            await("An empty schedule keeps clear too", () -> trial.gap() >= 4);
            trial.addPlayers(8);
            button(trial.controller, "generateScheduleButton").fire();
            letAnimationRun(2.5);
            assertTrue("The page buttons stay above the button, not at " + trial.gap(), trial.gap() >= 4);
            assertTrue("Several games still show", trial.list().getHeight() >= 4 * 36);
            assertTrue("The list only shrinks for the button", trial.list().getHeight() < 6 * 36);

            startTournament(trial.stage, trial.controller);
            letAnimationRun(0.8);
            assertTrue("Six games show again", trial.list().getHeight() >= 6 * 36);
            Node nextPage = MainScreenTest.<Node>node(trial.controller, "roundsPagination").lookup(".right-arrow-button");
            assertTrue("The page buttons stay on the screen", bottom(nextPage) < trial.stage.getScene().getHeight() - 8);
        });
    }

    @Test public void withNoPlayersItDownloadsAndRestartsWithoutAsking() throws Exception
    {
        with("1.0.1", trial -> {
            trial.site.millisPerTenth = 80;
            awaitButton(trial);
            trial.button.fire();
            assertEquals("Downloading", trial.button.getAccessibleText());
            await("The app closes", () -> trial.closed == 1);
            assertNull(openDialog());
            assertEquals(1, trial.installed.size());
            assertArrayEquals(trial.site.installer(), Files.readAllBytes(trial.installed.getFirst()));
            assertEquals("Installing", trial.button.getAccessibleText());
        });
    }

    @Test public void playersAreOnlyLostAfterAgreeing() throws Exception
    {
        with("1.0.1", trial -> {
            awaitButton(trial);
            trial.addPlayers(3);
            List<String> said = answer(ButtonBar.ButtonData.CANCEL_CLOSE);
            trial.button.fire();
            assertEquals(List.of(WARNING), said);
            letAnimationRun(0.4);
            assertEquals("Update Available", trial.button.getAccessibleText());
            assertEquals(3, players(trial.controller).size());
            assertEquals("Nothing is downloaded", 1, trial.site.requests.size());

            answer(ButtonBar.ButtonData.YES);
            trial.button.fire();
            await("The app closes", () -> trial.closed == 1);
        });
    }

    /** Everything that changes the tournament, all of which is in use once there is a schedule and a chosen player. */
    private static List<Node> setupControls(Trial trial)
    {
        List<Node> controls = new ArrayList<>();
        for(String name : List.of("addPlayerButton", "removePlayerButton", "generateScheduleButton",
            "startEndTournamentButton", "gamesEachSpinner", "playersAdvancingSpinner", "thirdPlaceGameCheckBox",
            "editScheduleToggle", "scoreToWinTextField")) controls.add(node(trial.controller, name));
        return controls;
    }

    private static void assertLocked(Trial trial, boolean locked)
    {
        for(Node control : setupControls(trial)) assertEquals(control.getId(), locked, control.isDisabled());
        TableView<?> table = node(trial.controller, "playersTableView");
        assertEquals("Renaming", !locked, table.isEditable());
        assertFalse("The game log stays open to look at", button(trial.controller, "viewGameHistoryButton").isDisabled());
        assertFalse("So does the bracket", button(trial.controller, "viewBracketButton").isDisabled());
    }

    private static void prepareEverything(Trial trial)
    {
        trial.addPlayers(6);
        spinner(trial.controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
        button(trial.controller, "generateScheduleButton").fire();
        letAnimationRun(2.5);
        TableView<?> table = node(trial.controller, "playersTableView");
        table.getSelectionModel().select(1);
        letAnimationRun(0.3);
    }

    private static void point(Trial trial, boolean at)
    {
        MouseEvent event = new MouseEvent(at ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_EXITED, 5, 5, 5, 5,
            MouseButton.NONE, 0, false, false, false, false, false, false, false, false, false, false, null);
        trial.button.fireEvent(event);
        // The scene normally sets this as it follows the mouse, which these events bypass.
        try
        {
            var hover = Node.class.getDeclaredMethod("setHover", boolean.class);
            hover.setAccessible(true);
            hover.invoke(trial.button, at);
        }
        catch(ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    @Test public void setupIsLockedDuringTheDownloadAndCancellingGivesItBack() throws Exception
    {
        with("1.0.1", trial -> {
            trial.site.millisPerTenth = 1500;
            awaitButton(trial);
            prepareEverything(trial);
            assertLocked(trial, false);
            answer(ButtonBar.ButtonData.YES);
            trial.button.fire();
            assertLocked(trial, true);

            trial.button.fire();
            assertLocked(trial, true);
            point(trial, true);
            assertEquals("A double click does not cancel", "Downloading", trial.button.getAccessibleText());
            letAnimationRun(1.2);
            assertEquals("Cancel", trial.button.getAccessibleText());
            point(trial, false);
            assertEquals("Downloading", trial.button.getAccessibleText());
            point(trial, true);
            assertEquals("Cancel", trial.button.getAccessibleText());

            trial.button.fire();
            assertEquals("Update Available", trial.button.getAccessibleText());
            assertLocked(trial, false);
            assertEquals(6, players(trial.controller).size());
            assertFalse(schedule(trial.controller).isEmpty());
            letAnimationRun(2);
            assertNull("Cancelling is not explained as a failure", openDialog());
            assertEquals(0, trial.closed);
            assertTrue(trial.installed.isEmpty());

            trial.site.millisPerTenth = 0;
            answer(ButtonBar.ButtonData.YES);
            trial.button.fire();
            await("It can be started again", () -> trial.closed == 1);
        });
    }

    @Test public void aFailedDownloadGivesSetupBack() throws Exception
    {
        with("1.0.1", trial -> {
            trial.site.tenthsSent = 4;
            trial.site.millisPerTenth = 100;
            awaitButton(trial);
            prepareEverything(trial);
            List<String> said = answer(ButtonBar.ButtonData.YES, ButtonBar.ButtonData.CANCEL_CLOSE);
            trial.button.fire();
            assertLocked(trial, true);
            await("It explains", () -> said.size() == 2);
            awaitOffer(trial);
            assertLocked(trial, false);
        });
    }

    @Test public void aFailedDownloadOrInstallerIsExplainedAndCanBeTriedAgain() throws Exception
    {
        with("1.0.1", trial -> {
            trial.site.tenthsSent = 4;
            awaitButton(trial);
            List<String> said = answer(ButtonBar.ButtonData.CANCEL_CLOSE, ButtonBar.ButtonData.CANCEL_CLOSE);
            trial.button.fire();
            await("It explains", () -> said.size() == 1);
            assertTrue(said.getFirst().contains("couldn't be downloaded"));
            awaitOffer(trial);

            trial.site.tenthsSent = 10;
            trial.refuseInstaller = true;
            trial.button.fire();
            await("It explains", () -> said.size() == 2);
            assertTrue(said.getLast().contains("couldn't be installed"));
            awaitOffer(trial);
            assertEquals(0, trial.closed);

            trial.refuseInstaller = false;
            trial.button.fire();
            await("The app closes", () -> trial.closed == 1);
        });
    }
}
