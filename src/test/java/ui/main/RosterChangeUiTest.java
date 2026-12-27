package ui.main;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Game;
import model.Player;
import model.Schedule;
import model.ScheduleFeasibility;
import org.junit.Test;
import ui.dialog.GamesEachDialog;
import ui.schedule.DiscountSweep;

/** Adding and removing players partway through a tournament. */
public class RosterChangeUiTest extends MainScreenTest
{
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

    /** Whether the row showing this game is struck through. */
    private static boolean struck(ListView<Game> list, Game game)
    {
        return list.lookupAll(".list-cell").stream()
            .filter(cell -> cell instanceof ListCell<?> row && row.isVisible() && row.getParent() != null
                && row.getParent().isVisible() && row.getItem() == game)
            .map(cell -> cell.lookup(".discount-strike"))
            .anyMatch(line -> line != null && line.isVisible() && line.getClip() == null);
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
                Game played = currentGame(controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                letAnimationRun(0.5);

                // Wherever the user is looking, the schedule comes back to the current round.
                Pagination pages = node(controller, "roundsPagination");
                pages.setCurrentPageIndex(2);
                letAnimationRun(0.5);
                ((TableView<Player>)node(controller, "playersTableView")).getSelectionModel().select(played.getWinner());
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

                Schedule schedule = schedule(controller);
                int current = schedule.getRoundIndex(currentGameIndex(controller));
                assertEquals("The schedule returns to the current round", current, pages.getCurrentPageIndex());
                ListView<Game> list = node(controller, "scheduleListView");
                Game discounted = list.getItems().stream().filter(Game::isDiscounted).findFirst().orElseThrow();
                DiscountSweep sweep = part(controller, "schedule.discountSweep");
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
                        assertFalse("The removal has finished first", (boolean)invoke(part(controller, "schedule.reveal"), "isPlaying"));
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
                TableView<Player> table = node(controller, "playersTableView");
                Player leader = table.getItems().getFirst();
                Label firstCard = node(controller, "player1ScoreLabel");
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
                        scoreboardPlaying(controller));
                List<Player> remainingBefore = new ArrayList<>(orderBefore);
                remainingBefore.remove(leader);
                if(!remainingBefore.equals(table.getItems()))
                    assertTrue("The standings glide to their new order", reorderPlaying(controller));
                for(int wait = 0; wait < 80 && (scoreboardPlaying(controller)
                    || reorderPlaying(controller)); wait++) letAnimationRun(0.05);
                assertFalse(reorderPlaying(controller));
                for(Node row : table.lookupAll(".table-row-cell")) assertEquals(0, row.getTranslateY(), 0.01);
            }
            finally { stage.close(); }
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
                List<Player> roster = players(controller);
                for(Player player : roster) player.updateStats(7, 3); // Prior retained statistics.
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                Schedule original = schedule(controller);
                Game played = original.getGame(0);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertNotNull(played.getScoreA());
                Player departing = played.getWinner();
                TableView<Player> table = node(controller, "playersTableView");
                table.getSelectionModel().select(departing);
                assertFalse(button(controller, "removePlayerButton").isDisabled());

                spinner(controller, "player2Spinner").getValueFactory().setValue(1);
                closeActiveScoreWarning();
                button(controller, "removePlayerButton").fire();
                assertSame(original, schedule(controller));
                assertEquals(4, roster.size());
                assertEquals(Integer.valueOf(1), spinner(controller, "player2Spinner").getValue());
                spinner(controller, "player2Spinner").getValueFactory().setValue(0);
                int winsBefore = departing.getWins();
                Platform.runLater(() -> ((Button)activeDialog().lookupButton(ButtonType.CANCEL)).fire());
                button(controller, "removePlayerButton").fire();
                assertSame(original, schedule(controller));
                assertFalse(played.isDiscounted());
                assertEquals(winsBefore, departing.getWins());
                assertEquals(4, roster.size());

                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                Schedule rebuilt = schedule(controller);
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
                ((DiscountSweep)part(controller, "schedule.discountSweep")).finish();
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
                javafx.scene.control.Label counter = node(controller, "numGamesRemainingLabel");
                assertEquals(Integer.toString(rebuilt.getNumGamesRemaining()), counter.getText());
            }
            finally { stage.close(); }
        });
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
                TableView<Player> table = node(controller, "playersTableView");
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
            GamesEachDialog dialog = new GamesEachDialog(GamesEachDialog.Purpose.ADD_PLAYER, options, 3, 9, 3, 5);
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
                Schedule previous = schedule(controller);
                Game completed = previous.getGame(0);
                Game current = currentGame(controller);
                Platform.runLater(() -> ((Button)activeDialog().lookupButton(ButtonType.CANCEL)).fire());
                button(controller, "addPlayerButton").fire();
                assertSame(previous, schedule(controller));
                assertSame(current, currentGame(controller));
                assertEquals(4, players(controller).size());
                assertEquals(Integer.valueOf(0), spinner(controller, "player1Spinner").getValue());
                for(int[] score : new int[][] {{3, 0}, {0, 4}, {2, 2}})
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(score[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(score[1]);
                    List<Player> rosterBefore = players(controller);
                    var coloursBefore = rosterBefore.stream().map(Player::getColour).toList();
                    closeActiveScoreWarning();
                    button(controller, "addPlayerButton").fire();
                    assertSame(previous, schedule(controller));
                    assertSame(current, currentGame(controller));
                    assertEquals(4, players(controller).size());
                    List<Player> rosterAfter = players(controller);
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
                Schedule rebuilt = schedule(controller);
                assertNotSame(previous, rebuilt);
                assertEquals(5, players(controller).size());
                assertSame(completed, rebuilt.getGame(0));
                assertNotNull(completed.getWinner());
                assertEquals(1, completed.getWinner().getWins());
                assertEquals(Integer.valueOf(2), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(0), spinner(controller, "player1Spinner").getValue());
                assertFalse(((Game)currentGame(controller)).getPlayed());

                // Roster changes are separate from the schedule-edit draft.
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                MainScreenTest.<TableView<Player>>node(controller, "playersTableView").getSelectionModel().selectFirst();
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                button(controller, "addPlayerButton").fire();
                button(controller, "removePlayerButton").fire();
                assertEquals(5, players(controller).size());
                assertTrue(editing(controller));
                assertEquals(0, schedule(controller).getPlayoffPlayerCount());
                assertEquals(Integer.valueOf(2), spinner(controller, "playersAdvancingSpinner").getValue());
                button(controller, "generateScheduleButton").fire();
                assertEquals(2, schedule(controller).getPlayoffPlayerCount());
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                MainScreenTest.<TableView<Player>>node(controller, "playersTableView").getSelectionModel().selectFirst();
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
                Schedule completed = schedule(controller);
                assertEquals(0, completed.getNumGamesRemaining());
                assertFalse(completed.hasPlayoffs());
                assertFalse("The roster stays open until the victors are awarded", button(controller, "addPlayerButton").isDisabled());
                button(controller, "endGameButton").fire(); // Award Victors.
                List<Player> roster = players(controller);
                assertTrue(roster.stream().anyMatch(player -> player.getPlacement() == 1));
                assertTrue(button(controller, "addPlayerButton").isDisabled());
                MainScreenTest.<TableView<Player>>node(controller, "playersTableView").getSelectionModel().selectFirst();
                assertTrue(button(controller, "removePlayerButton").isDisabled());
                button(controller, "addPlayerButton").fire();
                assertSame(completed, schedule(controller));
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
                assertFalse(schedule(controller).playoffsStarted());
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                javafx.scene.control.Pagination pages = node(controller, "roundsPagination");
                assertEquals(0, pages.getCurrentPageIndex());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                assertTrue(spinner(controller, "player2Spinner").isDisabled());
                assertEquals("", ((javafx.scene.control.Label)node(controller, "player1ScoreLabel")).getText());
                assertEquals("", ((javafx.scene.control.Label)node(controller, "player2ScoreLabel")).getText());
                assertFalse(button(controller, "addPlayerButton").isDisabled());
                MainScreenTest.<TableView<Player>>node(controller, "playersTableView").getSelectionModel().selectFirst();
                assertFalse(button(controller, "removePlayerButton").isDisabled());
                assertFalse(button(controller, "generateScheduleButton").isDisabled());
                stage.getScene().getRoot().applyCss();
                assertTrue(button(controller, "endGameButton").getFont().getSize() < 24);
                button(controller, "endGameButton").fire();
                assertTrue(schedule(controller).playoffsStarted());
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
                assertEquals(3, schedule(controller).getPlayoffPlayerCount());
                assertFalse(schedule(controller).playoffsStarted());
                Game pending = currentGame(controller);
                assertSame(pending, schedule(controller).getGame(currentGameIndex(controller)));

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
                TableView<Player> table = node(controller, "playersTableView");
                table.getSelectionModel().selectLast();
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                finishPreliminaryGames(controller);

                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(0);
                button(controller, "generateScheduleButton").fire();
                assertNull(currentGame(controller));
                // Without playoffs the finished round robin waits for Award Victors, so playoffs can still be added.
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                assertFalse(button(controller, "endGameButton").isDisabled());
                button(controller, "generateScheduleButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                assertEquals("Start Playoffs", button(controller, "endGameButton").getText());
                assertFalse(schedule(controller).playoffsStarted());
                button(controller, "endGameButton").fire();
                assertTrue(schedule(controller).playoffsStarted());
                skipAndContinuePlayoffIntro(stage, controller);
                assertTrue(((Game)currentGame(controller)).isReady());
            }
            finally { stage.close(); }
        });
    }
}
