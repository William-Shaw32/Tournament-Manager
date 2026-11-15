package utilities;

import static org.junit.Assert.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import controllers.MainController;
import data_classes.Game;
import data_classes.Player;
import data_classes.Schedule;
import data_classes.ScheduleFeasibility;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import javafx.stage.Window;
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
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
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
            return loader.getController();
        }
        catch(Exception exception) { throw new AssertionError(exception); }
    }

    private static Button button(MainController controller, String name) { return field(controller, name); }
    private static Spinner<Integer> spinner(MainController controller, String name) { return field(controller, name); }

    private static DialogPane activeDialog()
    {
        for(Window window : Window.getWindows())
            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane)
                return pane;
        throw new AssertionError("Expected add-player dialog");
    }

    private static void chooseSameAndAnswerScoreWarning(boolean yes)
    {
        Platform.runLater(() ->
        {
            DialogPane pane = activeDialog();
            ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
            Platform.runLater(() ->
            {
                DialogPane warning = activeDialog();
                assertEquals("Add Player: Regenerate Unplayed Games", warning.getHeaderText());
                assertEquals("This action will discard the score of the current game", warning.getContentText());
                ButtonType answer = warning.getButtonTypes().stream().filter(b -> b.getButtonData()
                    == (yes ? ButtonBar.ButtonData.YES : ButtonBar.ButtonData.CANCEL_CLOSE)).findFirst().orElseThrow();
                ((Button)warning.lookupButton(answer)).fire();
            });
            ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
            ((Button)pane.lookupButton(confirm)).fire();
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
                button(controller, "startEndTournamentButton").fire();
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                Schedule previous = field(controller, "schedule");
                Game completed = previous.getGame(0);
                Game current = field(controller, "currentGame");
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                Platform.runLater(() -> ((Button)activeDialog().lookupButton(ButtonType.CANCEL)).fire());
                button(controller, "addPlayerButton").fire();
                assertSame(previous, field(controller, "schedule"));
                assertSame(current, field(controller, "currentGame"));
                assertEquals(4, ((ArrayList<?>)field(controller, "players")).size());
                assertEquals(Integer.valueOf(3), spinner(controller, "player1Spinner").getValue());
                for(int[] score : new int[][] {{3, 0}, {0, 4}})
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(score[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(score[1]);
                    int coloursBefore = field(controller, "numColoursGenerated");
                    chooseSameAndAnswerScoreWarning(false);
                    button(controller, "addPlayerButton").fire();
                    assertSame(previous, field(controller, "schedule"));
                    assertSame(current, field(controller, "currentGame"));
                    assertEquals(4, ((ArrayList<?>)field(controller, "players")).size());
                    assertEquals(coloursBefore, (int)field(controller, "numColoursGenerated"));
                    assertEquals(Integer.valueOf(score[0]), spinner(controller, "player1Spinner").getValue());
                    assertEquals(Integer.valueOf(score[1]), spinner(controller, "player2Spinner").getValue());
                }
                chooseSameAndAnswerScoreWarning(true);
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

                // Adding while a bracket edit is pending must not silently confirm it.
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                Platform.runLater(() ->
                {
                    DialogPane pane = activeDialog();
                    ((ToggleButton)pane.lookup("#length-same")).setSelected(true);
                    ButtonType confirm = pane.getButtonTypes().stream().filter(b -> b != ButtonType.CANCEL).findFirst().orElseThrow();
                    ((Button)pane.lookupButton(confirm)).fire();
                });
                button(controller, "addPlayerButton").fire();
                assertEquals(6, ((ArrayList<?>)field(controller, "players")).size());
                assertEquals(Boolean.TRUE, field(controller, "editingBracket"));
                assertEquals(0, ((Schedule)field(controller, "schedule")).getPlayoffPlayerCount());
                assertEquals(Integer.valueOf(2), spinner(controller, "playersAdvancingSpinner").getValue());
                button(controller, "generateScheduleButton").fire();
                assertEquals(2, ((Schedule)field(controller, "schedule")).getPlayoffPlayerCount());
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
                button(controller, "startEndTournamentButton").fire();
                for(int i = 0; i < 4; i++)
                {
                    assertFalse(button(controller, "addPlayerButton").isDisabled());
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                Schedule completed = field(controller, "schedule");
                assertEquals(0, completed.getNumGamesRemaining());
                assertFalse(completed.hasPlayoffs());
                ArrayList<Player> roster = field(controller, "players");
                assertTrue(roster.stream().anyMatch(player -> player.getPlacement() == 1));
                assertTrue(button(controller, "addPlayerButton").isDisabled());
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
                button(controller, "startEndTournamentButton").fire();
                for(int i = 0; i < 4; i++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                assertTrue(((Schedule)field(controller, "schedule")).playoffsStarted());
                assertTrue(button(controller, "addPlayerButton").isDisabled());
            }
            finally { stage.close(); }
        });
    }
}
