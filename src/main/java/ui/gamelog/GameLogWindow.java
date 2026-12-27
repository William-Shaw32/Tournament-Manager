package ui.gamelog;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Schedule;
import ui.motion.ViewerPortal;

/**
 * The game log in its own window beside the main screen. The window is built the first time it is opened
 * and then kept, so every call here is safe whether or not it has ever been opened.
 */
public final class GameLogWindow
{
    private final Supplier<Schedule> schedule;
    private Stage stage;
    private GameLogView view;

    public GameLogWindow(Supplier<Schedule> schedule)
    {
        this.schedule = schedule;
    }

    /** Opens the log, or brings it to the front when it is already open. */
    public void open(Window owner)
    {
        if(isOpen()) show((Stage)owner);
        else ViewerPortal.openAfterClick(owner, () -> show((Stage)owner));
    }

    public boolean isOpen() { return stage != null && stage.isShowing(); }

    /** Updates the log after the schedule or its results change. */
    public void refresh()
    {
        if(view != null) view.refresh(schedule.get());
    }

    /** Turns back a page if this round is showing, so its games can be put in order out of sight. */
    public void leaveRound(int round)
    {
        if(view != null) view.leaveRound(round);
    }

    /**
     * Reveals a round alongside the schedule, when the log is open
     * @param firstPendingRow The first game to reveal, or -1 for every game
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    public void reveal(int round, int firstPendingRow, BooleanSupplier ready)
    {
        if(isOpen()) view.reveal(round, firstPendingRow, ready);
    }

    /** Sweeps the log's games away alongside the schedule, when the log is open. */
    public void clear()
    {
        if(isOpen()) view.clear();
    }

    /** Opens the game log, or brings it forward when it is already open. */
    private void show(Stage owner)
    {
        if(schedule.get().isEmpty()) return;
        if(stage == null) create(owner);
        refresh();
        ViewerPortal.show(stage);
        view.applyCss();
        // Never let the window get too short to show the log's controls.
        double windowFrameHeight = Math.max(0, stage.getHeight() - stage.getScene().getHeight());
        double minimumHeight = Math.ceil(view.minHeight(-1) + windowFrameHeight);
        stage.setMinHeight(minimumHeight);
        if(stage.getHeight() < minimumHeight) stage.setHeight(minimumHeight);
        stage.toFront();
        stage.requestFocus();
    }

    /** Creates the window once, sized for the screen the main window is on. */
    private void create(Stage owner)
    {
        view = new GameLogView();
        stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("View Game Log");
        stage.getIcons().addAll(owner.getIcons());
        stage.setScene(new Scene(view));
        ViewerPortal.enableClosing(stage);
        stage.setMinWidth(660);
        Rectangle2D screen = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
            owner.getWidth(), owner.getHeight()).getFirst().getVisualBounds();
        stage.setWidth(Math.min(860, screen.getWidth() * 0.9));
        stage.setHeight(Math.min(660, screen.getHeight() * 0.9));
    }
}
