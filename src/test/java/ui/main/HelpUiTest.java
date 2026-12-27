package ui.main;

import static org.junit.Assert.*;
import java.util.List;
import java.util.concurrent.FutureTask;
import model.Player;
import model.Schedule;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Rectangle2D;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TableView;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.Test;

/** The info buttons and the help they open. */
public class HelpUiTest extends MainScreenTest
{
    /** Finds an Info window owned by the main screen or by the active dialog. */
    private static Stage openDatapad(Window owner)
    {
        Stage datapad = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
            .filter(window -> window.getOwner() == owner && "Info".equals(window.getTitle())).findFirst().orElseThrow();
        for(int step = 0; step < 80 && datapad.getOpacity() < 1; step++) letAnimationRun(0.05);
        assertEquals(1, datapad.getOpacity(), 0);
        return datapad;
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
                Schedule original = schedule(controller);
                TableView<Player> players = node(controller, "playersTableView");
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
                    assertSame(original, schedule(controller));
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
}
