package ui.main;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import model.Game;
import model.Player;
import model.Schedule;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.Test;

/** The separate bracket window. */
public class BracketWindowUiTest extends MainScreenTest
{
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
                Stage bracket = part(controller, "bracketStage");
                assertTrue(bracket.isShowing());

                TableView<Player> table = node(controller, "playersTableView");
                Player renamed = table.getItems().getFirst();
                String before = renamed.getName();
                assertTrue("The player is named in the bracket", bracket.getScene().getRoot().lookupAll(".bracket-player")
                    .stream().anyMatch(node -> node instanceof Label label && before.equals(label.getText())));
                var nameColumn = (javafx.scene.control.TableColumn<Player, String>)table.getColumns().getFirst();
                var position = new javafx.scene.control.TablePosition<>(table, table.getItems().indexOf(renamed), nameColumn);
                var commit = new javafx.scene.control.TableColumn.CellEditEvent<>(table, position,
                    javafx.scene.control.TableColumn.editCommitEvent(), "Nova");
                commitName(controller, commit);

                letAnimationRun(0.05);
                Object bracketMotion = field(part(controller, "bracketController"), "textMotion");
                java.util.Map<?, ?> changes = field(bracketMotion, "changes");
                assertFalse("The bracket crossfades the new name", changes.isEmpty());
                assertTrue(bracket.getScene().getRoot().lookupAll(".bracket-player")
                    .stream().anyMatch(node -> node instanceof Label label && "Nova".equals(label.getText())));
                letAnimationRun(0.5);
                assertTrue("The crossfade finishes", changes.isEmpty());

                // When the final has a winner, the champion line fades in rather than popping up.
                Schedule schedule = schedule(controller);
                for(Schedule.Round round : schedule.getPlayoffRounds())
                    for(Game game : round.getGames()) if(!game.getPlayed()) game.finish(11, 5);
                invoke(controller, "refreshBracketView");
                Label status = field(part(controller, "bracketController"), "bracketStatusLabel");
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
                Object bracket = part(controller, "bracketController");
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
                Object bracket = part(controller, "bracketController");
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
                Object view = part(controller, "bracketController");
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
                Stage history = part(controller, "historyStage");
                Stage bracket = part(controller, "bracketStage");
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
}
