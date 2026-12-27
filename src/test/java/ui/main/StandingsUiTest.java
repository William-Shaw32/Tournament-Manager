package ui.main;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Player;
import model.Schedule;
import org.junit.Test;

/** The players table: numbers, order, eliminations and medals. */
public class StandingsUiTest extends MainScreenTest
{
    /** The vertical start of a changing number: 0 for a crossfade, nonzero for a spin. */
    private static double incomingDrift(Object motion, Text shown)
    {
        java.util.Map<Text, ?> changes = field(motion, "changes");
        Object change = changes.get(shown);
        assertNotNull("The number should be animating", change);
        Text incoming = field(change, "incoming");
        return incoming.getTranslateY();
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
                ListView<?> list = node(controller, "scheduleListView");
                Object played = currentGame(controller);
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
                TableView<Player> table = node(controller, "playersTableView");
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

    @Test public void onlyGameResultsSpinWhileSetupAndRecountsCrossfade() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                Object motion = part(controller, "textMotion");
                Label remaining = node(controller, "numGamesRemainingLabel");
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
                TableView<Player> table = node(controller, "playersTableView");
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
                Object motion = part(controller, "textMotion");
                java.util.Map<?, ?> spins = field(motion, "changes");
                Label remaining = node(controller, "numGamesRemainingLabel");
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
                TableView<Player> table = node(controller, "playersTableView");
                List<Player> standings = players(controller);
                Schedule schedule = schedule(controller);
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
                Schedule schedule = schedule(controller);
                while(schedule.getNumGamesRemaining() > 0)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    if(schedule.getNumGamesRemaining() > 0) settleScoreboard();
                }
                // A round robin with no playoffs waits for Award Victors before handing out places.
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                List<Player> standings = players(controller);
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
                Schedule schedule = schedule(controller);
                Button endGame = button(controller, "endGameButton");
                while(!"Start Playoffs".equals(endGame.getText()))
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    endGame.fire();
                    settleScoreboard();
                }
                endGame.fire();
                assertTrue(schedule.playoffsStarted());
                List<Player> standings = players(controller);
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
                Schedule schedule = schedule(controller);
                TableView<Player> table = node(controller, "playersTableView");
                List<Player> roster = players(controller);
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
                TableView<Player> table = node(controller, "playersTableView");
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

    @Test public void playersTableFillsThePlayersPanelBeforeScrolling() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                TableView<Player> table = node(controller, "playersTableView");
                VBox panel = node(controller, "standingsPanel");
                VBox heading = node(controller, "standingsHeader");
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
}
