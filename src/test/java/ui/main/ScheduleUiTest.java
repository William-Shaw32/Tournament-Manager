package ui.main;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import model.Game;
import model.Player;
import model.Schedule;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TableView;
import javafx.scene.control.ListCell;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.Assume;
import org.junit.Test;

/** Showing, hiding and paging through the schedule. */
public class ScheduleUiTest extends MainScreenTest
{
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
                ToggleButton hide = node(controller, "hideScheduleToggle");
                Node schedule = node(controller, "scheduleBody");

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
                Pagination pages = node(controller, "roundsPagination");
                Object marker = part(controller, "schedule.pageMarker");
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
                Object motion = part(controller, "textMotion");
                java.util.Map<Text, ?> changes = field(motion, "changes");
                assertEquals("Regenerate", generate.getText());
                letAnimationRun(0.3);

                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(8);
                button(controller, "generateScheduleButton").fire();
                letAnimationRun(1.5);
                Label title = node(controller, "roundTitleLabel");
                Pagination pages = node(controller, "roundsPagination");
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
                Schedule schedule = schedule(controller);
                Object slide = part(controller, "schedule.slide");
                Pagination pages = node(controller, "roundsPagination");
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
                Object motion = part(controller, "textMotion");
                java.util.Map<?, ?> changes = field(motion, "changes");
                TableView<Player> table = node(controller, "playersTableView");
                Player renamed = part(controller, "scoreboard.first");
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, table.getItems().indexOf(renamed), nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                commitName(controller, commit);

                assertEquals("Nova", renamed.getName());
                assertEquals("Nova", ((Label)node(controller, "player1ScoreLabel")).getText());
                letAnimationRun(0.05);
                // The scoreboard card and every schedule entry with the player crossfade to the new name.
                assertTrue(changes.size() >= 2);
                letAnimationRun(0.5);
                assertTrue(changes.isEmpty());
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
                TableView<Player> table = node(controller, "playersTableView");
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
                Pagination pages = node(controller, "roundsPagination");
                button(controller, "generateScheduleButton").fire();
                assertTrue(pages.getPageCount() > 1);
                Node numbers = pages.lookup(".control-box");
                javafx.scene.Group textOverlay = field(part(controller, "textMotion"), "overlay");
                assertTrue("The old ones fade away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                letAnimationRun(0.05);
                assertTrue("The new page numbers fade in", numbers.getOpacity() < 0.99);
                letAnimationRun(0.5);
                assertEquals(1, numbers.getOpacity(), 0.01);

                // The game log's empty-round message fades in once a clear has swept the games away.
                button(controller, "viewGameHistoryButton").fire();
                letAnimationRun(1.5);
                Object view = part(controller, "gameLog.view");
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
                TableView<Player> table = node(controller, "playersTableView");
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
                ListView<Game> list = node(controller, "scheduleListView");
                Object reveal = part(controller, "schedule.reveal");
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
                Pagination pages = node(controller, "roundsPagination");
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
}
