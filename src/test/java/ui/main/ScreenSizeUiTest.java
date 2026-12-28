package ui.main;

import static org.junit.Assert.*;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Player;
import org.junit.Test;
import ui.dialog.Alerts;

/** How the app fits the screens of common laptops. */
public class ScreenSizeUiTest extends MainScreenTest
{
    /** The room inside a maximized window at 1920 x 1080 zoomed to 150% and 125%, and at 1366 x 768. */
    private static final double[][] LAPTOPS = {{1280, 649}, {1366, 697}, {1536, 793}};
    private static final List<String> NAMES = List.of("Grandma Shaw", "Christopher", "Bartholomew", "Alexandria");

    /** Whether a label shows all of its text, rather than ending in dots. */
    private static boolean showsAll(Labeled label)
    {
        return label.lookupAll(".text").stream().anyMatch(node -> ((Text)node).getText().equals(label.getText()));
    }

    private static double left(Node node) { return node.localToScene(node.getLayoutBounds()).getMinX(); }
    private static double top(Node node) { return node.localToScene(node.getLayoutBounds()).getMinY(); }
    private static double bottom(Node node) { return node.localToScene(node.getLayoutBounds()).getMaxY(); }
    private static double right(Node node) { return node.localToScene(node.getLayoutBounds()).getMaxX(); }

    @Test public void longNamesFitBesideTheirTrophiesAndTheSidesMatch() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(String name : NAMES)
                {
                    button(controller, "addPlayerButton").fire();
                    players(controller).getLast().setName(name);
                }
                for(int i = 0; i < 3; i++) players(controller).get(i).setPlacement(i + 1);
                TableView<Player> table = node(controller, "playersTableView");
                for(double[] size : LAPTOPS)
                {
                    resize(stage, size[0], size[1]);
                    table.refresh();
                    letAnimationRun(0.3);
                    String at = " at " + size[0] + " wide";
                    Region standings = node(controller, "standingsPanel");
                    Region schedule = node(controller, "schedulePanel");
                    assertEquals("The sides are equally wide" + at, schedule.getWidth(), standings.getWidth(), 1);
                    assertTrue("Everything fits across" + at, left(standings) >= -1 && right(schedule) <= size[0] + 1);
                    for(String name : NAMES)
                    {
                        Labeled cell = table.lookupAll(".table-cell").stream().map(Labeled.class::cast)
                            .filter(shown -> name.equals(shown.getText())).findFirst().orElseThrow();
                        assertTrue(name + " is shown whole" + at, showsAll(cell));
                    }
                    for(Node heading : table.lookupAll(".column-header .label"))
                        assertTrue(((Label)heading).getText() + " is shown whole" + at, showsAll((Label)heading));
                }
                assertEquals("Three trophies", 3, table.lookupAll(".placement-trophy").size());
            }
            finally { stage.close(); }
        });
    }

    @Test public void theControlsStayClearOfTheScoreboardAndOnTheScreen() throws Exception
    {
        onFxThread(20, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(double[] size : LAPTOPS)
                {
                    resize(stage, size[0], size[1]);
                    String at = " at " + size[0] + " x " + size[1];
                    double scoreboard = bottom(node(controller, "player2Spinner"));
                    for(String control : List.of("endGameButton", "scoreToWinTextField"))
                    {
                        double gap = top(node(controller, control)) - scoreboard;
                        assertTrue(control + " is only " + gap + " below the scoreboard" + at, gap >= 29);
                    }
                    assertTrue("The bottom row is on the screen" + at,
                        bottom(node(controller, "startEndTournamentButton")) <= size[1] - 8);
                    assertTrue("The title is on the screen" + at, top(node(controller, "bannerLabel")) >= 0);
                }
            }
            finally { stage.close(); }
        });
    }

    /** The scale of the display decides whether an unprotected message is cut, so this checks the protection too. */
    @Test public void messagesAreNeverShorterThanTheirText() throws Exception
    {
        onFxThread(20, () ->
        {
            for(Alert alert : List.of(Alerts.blocked("Cannot add or remove player while there is an active game score"),
                Alerts.endEarly(), Alerts.clearStats(), Alerts.shuffleSeeds(), Alerts.confirmUpdate()))
            {
                alert.show();
                try
                {
                    letAnimationRun(0.15);
                    var pane = alert.getDialogPane();
                    assertEquals(Region.USE_PREF_SIZE, pane.getMinHeight(), 0);
                    assertTrue(pane.getContentText(), pane.getHeight() >= pane.prefHeight(pane.getWidth()) - 1);
                    assertTrue(pane.getContentText(), showsAll((Label)pane.lookup(".content.label")));
                }
                finally { alert.hide(); }
            }
        });
    }
}
