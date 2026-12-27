package ui.main;

import static org.junit.Assert.*;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Game;
import model.Player;
import org.junit.Test;

/** Choosing players and settings before a tournament starts. */
public class SetupUiTest extends MainScreenTest
{
    @Test public void gamesEachSpinsWhileFollowingTheRosterAndFadesWhenItReturns() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.5);
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                Text shown = (Text)gamesEach.getEditor().lookup(".text");
                assertEquals(Integer.valueOf(2), gamesEach.getValue());

                button(controller, "addPlayerButton").fire();
                assertEquals(Integer.valueOf(3), gamesEach.getValue());
                assertEquals("Following the roster spins", 1, ghosts(gamesEach));
                assertTrue("A rising count arrives from below", shown.getTranslateY() > 0);
                letAnimationRun(0.5);

                gamesEach.getValueFactory().setValue(1);
                letAnimationRun(0.5);
                button(controller, "addPlayerButton").fire();
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                assertEquals("Returning from a chosen value fades", 1, ghosts(gamesEach));
                assertEquals("A return has no direction", 0, shown.getTranslateY(), 0.01);
                assertTrue(shown.getOpacity() < 1);
            }
            finally { stage.close(); }
        });
    }

    @Test public void hoverColoursTheTableTheThirdPlaceBoxAndEditModeEaseIn() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                letAnimationRun(0.2);

                // The players table fades in with the first player.
                TableView<Player> table = node(controller, "playersTableView");
                assertFalse(table.isVisible());
                double[] faintest = {1};
                table.opacityProperty().addListener((property, was, now) -> faintest[0] = Math.min(faintest[0], now.doubleValue()));
                button(controller, "addPlayerButton").fire();
                assertTrue(table.isVisible());
                letAnimationRun(0.4);
                assertTrue("The table fades in", faintest[0] < 0.5);
                assertEquals(1, table.getOpacity(), 0.01);

                // A hovered button eases to its hover colour.
                Button add = button(controller, "addPlayerButton");
                Object resting = add.getBackground().getFills().getFirst().getFill();
                add.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), true);
                letAnimationRun(0.06);
                Object partway = add.getBackground().getFills().getFirst().getFill();
                letAnimationRun(0.3);
                Object hovered = add.getBackground().getFills().getFirst().getFill();
                assertNotEquals("Hovering changes the colour", resting, hovered);
                assertNotEquals("The hover colour eases in", hovered, partway);
                assertNotEquals(resting, partway);
                add.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), false);

                // The 3rd place option fades in once four players advance.
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                CheckBox thirdPlace = node(controller, "thirdPlaceGameCheckBox");
                Spinner<Integer> advancing = spinner(controller, "playersAdvancingSpinner");
                advancing.getValueFactory().setValue(3);
                letAnimationRun(0.4);
                assertFalse(thirdPlace.isVisible());
                advancing.getValueFactory().setValue(4);
                letAnimationRun(0.08);
                assertTrue("The 3rd place option fades in", thirdPlace.isVisible()
                    && thirdPlace.getOpacity() > 0.01 && thirdPlace.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertEquals(1, thirdPlace.getOpacity(), 0.01);
                advancing.getValueFactory().setValue(3);
                letAnimationRun(0.08);
                assertTrue("The 3rd place option fades out", thirdPlace.isVisible() && thirdPlace.getOpacity() < 0.99);
                letAnimationRun(0.3);
                assertFalse(thirdPlace.isVisible());

                // The gold edit border eases in.
                ListView<Game> list = dragSchedule(controller, 5, 4);
                letAnimationRun(0.3);
                Object plain = list.getBorder().getStrokes().getFirst().getTopStroke();
                ((ToggleButton)node(controller, "editScheduleToggle")).fire();
                letAnimationRun(0.08);
                Object easing = list.getBorder().getStrokes().getFirst().getTopStroke();
                letAnimationRun(0.4);
                Object gold = list.getBorder().getStrokes().getFirst().getTopStroke();
                assertNotEquals("Edit mode changes the border", plain, gold);
                assertNotEquals("The edit border eases in", gold, easing);
                assertNotEquals(plain, easing);
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void gamesEachStepsOverOddLengthsForAnOddRoster() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                assertEquals(Integer.valueOf(2), gamesEach.getValue());

                // Three players can only each play an even number of games.
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(6), gamesEach.getValue());
                step(gamesEach, false);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                Text shown = (Text)gamesEach.getEditor().lookup(".text");
                assertTrue("A step down still spins downward", shown.getTranslateY() < 0);
                letAnimationRun(0.3);

                // An even roster steps one at a time again.
                button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                assertEquals(Integer.valueOf(3), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());

                // Back to an odd roster, and an even length generates with no warning.
                ((TableView<Player>)node(controller, "playersTableView")).getSelectionModel().selectFirst();
                button(controller, "removePlayerButton").fire();
                letAnimationRun(0.4);
                assertEquals(Integer.valueOf(2), gamesEach.getValue());
                step(gamesEach, true);
                assertEquals(Integer.valueOf(4), gamesEach.getValue());
                button(controller, "generateScheduleButton").fire();
                assertFalse("The schedule is generated", schedule(controller).isEmpty());
            }
            finally { stage.close(); }
        });
    }

    @Test public void generatingKeepsFocusOffTheGameLog() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                letAnimationRun(0.4);
                Button generate = button(controller, "generateScheduleButton");
                Node gameLog = node(controller, "viewGameHistoryButton");
                generate.requestFocus();
                generate.fire();
                letAnimationRun(0.1);
                assertTrue("Generate waits for the reveal", generate.isDisabled());
                assertFalse("The game log is not singled out", gameLog.isFocused());
                Object reveal = part(controller, "schedule.reveal");
                for(int wait = 0; wait < 80 && (boolean)invoke(reveal, "isPlaying"); wait++) letAnimationRun(0.05);
                letAnimationRun(0.1);
                assertFalse(generate.isDisabled());
                assertFalse(gameLog.isFocused());
            }
            finally { stage.close(); }
        });
    }

    @Test public void setupRosterChangesStartThePlayoffSettingsOver() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                Spinner<Integer> spots = spinner(controller, "playersAdvancingSpinner");
                CheckBox thirdPlace = node(controller, "thirdPlaceGameCheckBox");
                spots.getValueFactory().setValue(4);
                thirdPlace.setSelected(true);
                button(controller, "addPlayerButton").fire();
                assertEquals("Adding a player resets the playoff spots", Integer.valueOf(0), spots.getValue());
                assertFalse("and the third place game", thirdPlace.isSelected());
                assertEquals(Integer.valueOf(5), spinner(controller, "gamesEachSpinner").getValue());

                spots.getValueFactory().setValue(4);
                thirdPlace.setSelected(true);
                TableView<Player> table = node(controller, "playersTableView");
                table.getSelectionModel().selectLast();
                button(controller, "removePlayerButton").fire();
                assertEquals("Removing a player resets them too", Integer.valueOf(0), spots.getValue());
                assertFalse(thirdPlace.isSelected());
                assertEquals(Integer.valueOf(4), spinner(controller, "gamesEachSpinner").getValue());
            }
            finally { stage.close(); }
        });
    }

    @Test public void theThirdPlaceOptionFollowsTheSettingsAndRemembersItsTick() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 3; i++) button(controller, "addPlayerButton").fire();
                Spinner<Integer> spots = spinner(controller, "playersAdvancingSpinner");
                Spinner<Integer> gamesEach = spinner(controller, "gamesEachSpinner");
                CheckBox thirdPlace = node(controller, "thirdPlaceGameCheckBox");
                spots.getValueFactory().setValue(2);
                assertTrue("Three players have no fourth", thirdPlace.isDisabled());
                button(controller, "addPlayerButton").fire();
                spots.getValueFactory().setValue(2);
                assertFalse(thirdPlace.isDisabled());
                thirdPlace.setSelected(true);

                spots.increment();
                assertEquals(Integer.valueOf(3), spots.getValue());
                assertTrue("Three spots have no third place game", thirdPlace.isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNull(schedule(controller).getThirdPlaceGame());
                spots.increment();
                assertFalse(thirdPlace.isDisabled());
                assertTrue("The tick survives passing through three", thirdPlace.isSelected());

                spots.getValueFactory().setValue(2);
                gamesEach.getValueFactory().setValue(0);
                assertFalse("It is offered with no round robin too", thirdPlace.isDisabled());
                button(controller, "generateScheduleButton").fire();
                assertNotNull(schedule(controller).getThirdPlaceGame());
            }
            finally { stage.close(); }
        });
    }
}
