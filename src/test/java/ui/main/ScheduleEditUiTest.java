package ui.main;

import static org.junit.Assert.*;
import ui.sound.ButtonSounds;
import java.util.ArrayList;
import java.util.concurrent.FutureTask;
import model.Game;
import model.Schedule;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ListCell;
import javafx.scene.control.skin.VirtualFlow;
import javafx.stage.Stage;
import org.junit.Assume;
import org.junit.Test;

/** Changing the length and playoffs partway through a tournament. */
public class ScheduleEditUiTest extends MainScreenTest
{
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
                Schedule previous = schedule(controller);
                Game result = previous.getGame(0);
                Game upcoming = currentGame(controller);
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
                assertSame(previous, schedule(controller));
                assertSame(upcoming, currentGame(controller));
                assertEquals(4, previous.getPlayoffPlayerCount());
                assertEquals("Confirm", button(controller, "generateScheduleButton").getText());
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                button(controller, "generateScheduleButton").fire();
                Schedule rebuilt = schedule(controller);
                assertNotSame(previous, rebuilt);
                assertSame(result, rebuilt.getGame(0));
                assertNotSame(upcoming, currentGame(controller));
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
                Object reveal = part(controller, "schedule.reveal");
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

                Pagination pages = node(controller, "roundsPagination");
                ListView<Game> list = node(controller, "scheduleListView");
                Schedule schedule = schedule(controller);
                Game current = currentGame(controller);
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
                assertSame(current, currentGame(controller));
                assertEquals(Integer.valueOf(3), score.getValue());
                assertFalse(pages.isDisabled());

                finishPreliminaryGames(controller);
                pages.setCurrentPageIndex(pages.getPageCount() - 1);
                edit.fire();
                advancing.getValueFactory().setValue(4);
                CheckBox thirdPlace = node(controller, "thirdPlaceGameCheckBox");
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
                Schedule previous = schedule(controller);
                Game lastResult = previous.getGame(27);
                Pagination pages = node(controller, "roundsPagination");
                pages.setCurrentPageIndex(2);

                adjustGamesEach(controller, "same");
                Schedule rebuilt = schedule(controller);
                assertNotSame(previous, rebuilt);
                assertSame(lastResult, rebuilt.getGame(27));
                assertSame(rebuilt.getGame(28), currentGame(controller));
                assertEquals(1, pages.getCurrentPageIndex());
                assertTrue(pages.isDisabled());

                ListView<Game> list = node(controller, "scheduleListView");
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
                    Schedule reduced = schedule(controller);
                    assertEquals(Integer.valueOf(1), spinner(controller, "gamesEachSpinner").getValue());
                    assertEquals("Modify", button(controller, "generateScheduleButton").getText());
                    if(advancing == 0)
                    {
                        assertEquals(0, reduced.getNumGamesRemaining());
                        assertNull(currentGame(controller));
                        // Finishing by an edit waits for Award Victors, just like the last game does.
                        assertFalse(button(controller, "addPlayerButton").isDisabled());
                        assertTrue("The game unloads", scoreboardPlaying(controller));
                        assertEquals("Award Victors", button(controller, "endGameButton").getText());
                        button(controller, "endGameButton").fire();
                        assertTrue("The medals animate", awardPlaying(controller));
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
                        assertFalse(((Game)currentGame(controller)).isPlayoff());
                        assertFalse(schedule(controller).playoffsStarted());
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
                Schedule original = schedule(controller);
                assertEquals("Modify", button(controller, "generateScheduleButton").getText());
                assertTrue(spinner(controller, "gamesEachSpinner").isDisabled());
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                button(controller, "generateScheduleButton").fire();
                assertFalse(spinner(controller, "gamesEachSpinner").isDisabled());
                assertFalse(spinner(controller, "playersAdvancingSpinner").isDisabled());
                assertFalse(((javafx.scene.control.CheckBox)node(controller, "thirdPlaceGameCheckBox")).isDisabled());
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
                assertSame(original, schedule(controller));
                assertTrue(editing(controller));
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
                assertSame(original, schedule(controller));
                assertEquals("Confirm", button(controller, "generateScheduleButton").getText());
                assertFalse(spinner(controller, "gamesEachSpinner").isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNotSame(original, schedule(controller));
                assertTrue(spinner(controller, "gamesEachSpinner").isDisabled());
                assertEquals("Modify", button(controller, "generateScheduleButton").getText());
            }
            finally { stage.close(); }
        });
    }
}
