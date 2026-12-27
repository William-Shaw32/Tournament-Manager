package ui.bracket;

import java.io.IOException;
import java.util.function.Supplier;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Schedule;
import ui.dialog.Alerts;
import ui.motion.ViewerPortal;

/**
 * The playoff bracket in its own window beside the main screen. The window is built the first time it is
 * opened and then kept, so every call here is safe whether or not it has ever been opened.
 */
public final class BracketWindow
{
    private final Supplier<Schedule> schedule;
    private Stage stage;
    private BracketView view;

    public BracketWindow(Supplier<Schedule> schedule)
    {
        this.schedule = schedule;
    }

    /** Opens the bracket, or brings it to the front when it is already open. */
    public void open(Window owner)
    {
        if(isOpen()) show((Stage)owner);
        else ViewerPortal.openAfterClick(owner, () -> show((Stage)owner));
    }

    public boolean isOpen() { return stage != null && stage.isShowing(); }

    /** Whether an open bracket is still loading the players who have just advanced. */
    public boolean isAdvancing() { return isOpen() && view.isAdvancing(); }

    /** Updates the bracket after the schedule or a player changes. */
    public void refresh()
    {
        if(view != null) view.refreshBracket(schedule.get());
    }

    /** Crossfades a player's new name, just like the schedule. */
    public void renamed(String before, String after)
    {
        if(view != null) view.renamed(before, after);
    }

    /** Opens the bracket, or brings it forward when it is already open. */
    private void show(Stage owner)
    {
        if(!BracketDiagram.isShowable(schedule.get())) return;
        try
        {
            if(stage == null) create(owner);
        }
        catch(IOException exception)
        {
            ViewerPortal.showAndWait(Alerts.message(Alert.AlertType.ERROR, "Bracket View",
                "Unable to open bracket", exception.getMessage()));
            return;
        }
        refresh();
        // The bracket is drawn before its portal takes the first snapshot.
        ViewerPortal.show(stage);
        stage.toFront();
        stage.requestFocus();
    }

    /** Creates the window once, sized for the bracket and centred on the screen the main window is on. */
    private void create(Stage owner) throws IOException
    {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bracket-view.fxml"));
        Parent root = loader.load();
        view = loader.getController();
        Stage window = new Stage();
        window.initOwner(owner);
        window.setTitle("View Playoff Bracket");
        window.getIcons().addAll(owner.getIcons());
        window.setScene(new Scene(root));
        ViewerPortal.enableClosing(window);
        window.setMinWidth(560);
        window.setMinHeight(400);
        Rectangle2D screen = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
            owner.getWidth(), owner.getHeight()).getFirst().getVisualBounds();
        // A large bracket opens sized for only the rounds it shows.
        int rounds = BracketDiagram.shownRoundCount(schedule.get());
        int capacity = 1 << rounds;
        window.setWidth(Math.min(screen.getWidth() * 0.92, Math.max(760, rounds * 240 + 80)));
        double minimumHeight = schedule.get().getThirdPlaceGame() == null ? 500 : 540;
        window.setHeight(Math.min(screen.getHeight() * 0.92, Math.max(minimumHeight, capacity / 2 * 82 + 130)));
        window.setX(screen.getMinX() + (screen.getWidth() - window.getWidth()) / 2);
        window.setY(screen.getMinY() + (screen.getHeight() - window.getHeight()) / 2);
        stage = window;
    }
}
