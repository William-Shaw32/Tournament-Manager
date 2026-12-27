package ui.main;

import static org.junit.Assert.*;
import model.Game;
import model.Player;
import model.Schedule;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.Test;

/** The separate game log window. */
public class GameLogUiTest extends MainScreenTest
{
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
                Object view = part(controller, "gameLog.view");
                java.util.Map<?, ?> changes = field(field(view, "textMotion"), "changes");
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.5);

                // A played game's score fades in and its status crossfades, icon included.
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                letAnimationRun(0.05);
                assertTrue("The score and status crossfade", changes.size() >= 2);
                Stage viewer = part(controller, "gameLog.stage");
                assertTrue("The old icon fades over the new one", viewer.getScene().getRoot().lookupAll(".table-cell").stream()
                    .anyMatch(cell -> cell instanceof javafx.scene.control.TableCell<?, ?> status
                        && status.getGraphic() instanceof javafx.scene.layout.StackPane holder && holder.getChildren().size() == 2));
                letAnimationRun(0.6);
                assertTrue("Every crossfade finishes", changes.isEmpty());

                // A renamed player crossfades in the log too.
                TableView<Player> table = node(controller, "playersTableView");
                Player renamed = table.getItems().getFirst();
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, 0, nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                commitName(controller, commit);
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
                Object view = part(controller, "gameLog.view");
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
                Stage viewer = part(controller, "gameLog.stage");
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
                Object view = part(controller, "gameLog.view");
                Object reorder = field(view, "reorder");
                Stage viewer = part(controller, "gameLog.stage");
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                Game moved = log.getItems().getFirst();

                // Dropping the first game of the round in last place glides it there in the log.
                moveGame(controller, 0, log.getItems().size()); // Dropped after the last game.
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
                Object view = part(controller, "gameLog.view");
                Object reveal = field(view, "reveal");
                Pagination pages = field(view, "pages");
                Stage viewer = part(controller, "gameLog.stage");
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
                ((javafx.scene.control.CheckBox)node(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage viewer = part(controller, "gameLog.stage");
                assertTrue(viewer.isShowing());
                Parent root = viewer.getScene().getRoot();
                TableView<Game> table = (TableView<Game>)root.lookup("#gameHistoryTable");
                javafx.scene.control.Pagination pages = (javafx.scene.control.Pagination)root.lookup("#historyPagination");
                Schedule schedule = schedule(controller);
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
                moveGame(controller, 3, 0);
                assertSame(moved, table.getItems().getFirst());
                assertEquals(schedule.getGamesInRound(0), table.getItems());

                pages.setCurrentPageIndex(1);
                assertEquals(schedule.getGamesInRound(1), table.getItems());
                button(controller, "viewGameHistoryButton").fire();
                assertSame(viewer, part(controller, "gameLog.stage"));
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

                ((TableView<Player>)node(controller, "playersTableView")).getSelectionModel().select(moved.getWinner());
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                schedule = schedule(controller);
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
                ((ui.gamelog.GameLogView)root).refresh(new Schedule());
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
                    Stage viewer = part(controller, "gameLog.stage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }
}
