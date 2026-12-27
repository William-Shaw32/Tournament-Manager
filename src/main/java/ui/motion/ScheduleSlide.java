package ui.motion;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javafx.animation.AnimationTimer;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Control;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;
import model.Game;

/**
 * Slides the schedule between rounds the same way the round title slides: the old round's games leave
 * the way the user paged, and the new round's games follow in behind them. The list already holds the
 * new round; the old round is a picture taken just before the change. The game log slides its table the
 * same way.
 */
public final class ScheduleSlide
{
    private static final double DURATION_MILLIS = 240;
    private static final double DISTANCE = 48;
    // The old round mostly clears before the new one shows, so similar rounds do not blur together.
    private static final double OUTGOING_CLEARS = 0.55;
    private static final double INCOMING_SHOWS = 0.3;

    /** The old round as it looked, and where it was. */
    public record Leaving(Image image, Bounds bounds) {}

    private final Pane root;
    private final Control list;
    /** The parts of each shown row that move, such as the schedule's matchups or the game log's rows. */
    private final Supplier<List<Node>> rows;
    private final Group overlay = new Group();
    private final Rectangle overlayClip = new Rectangle();
    private final ImageView leaving = new ImageView();
    private final Runnable layoutPass = this::paintRows;
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now)
        {
            // Inside the timer, a bare stop() would only stop the timer and skip the cleanup.
            if(elapsed() >= DURATION_MILLIS) ScheduleSlide.this.stop();
            else paintLeaving();
        }
    };
    private Scene pulseScene;
    private long startedAt;
    private int direction;
    private boolean playing;

    public ScheduleSlide(StackPane root, ListView<Game> list)
    {
        this(root, list, () -> {
            List<Node> graphics = new ArrayList<>();
            for(Node node : list.lookupAll(".list-cell"))
                if(node instanceof ListCell<?> cell && cell.getGraphic() != null) graphics.add(cell.getGraphic());
            return graphics;
        });
    }

    /**
     * @param root The window's root, which holds the picture of the old round
     * @param list The scrolling view of one round
     * @param rows The parts of each shown row that slide in
     */
    public ScheduleSlide(Pane root, Control list, Supplier<List<Node>> rows)
    {
        this.root = root;
        this.list = list;
        this.rows = rows;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        overlay.setClip(overlayClip);
        overlay.getChildren().add(leaving);
        overlay.setVisible(false);
        root.getChildren().add(overlay);
    }

    public boolean isPlaying() { return playing; }

    /** Takes a picture of the round on screen, or returns null when there is nothing to slide. */
    public Leaving capture()
    {
        Scene scene = list.getScene();
        Node viewport = list.lookup(".clipped-container");
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing() || viewport == null
            || rows.get().isEmpty() || !list.isVisible() || list.getParent() == null || !list.getParent().isVisible())
            return null;
        double scale = scene.getWindow().getOutputScaleX();
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        Image image = viewport.snapshot(parameters, null);
        Bounds bounds = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
        return new Leaving(image, bounds);
    }

    /**
     * Slides from the captured round to the one now in the list
     * @param direction Positive when moving to a later round, negative for an earlier one
     */
    public void play(Leaving old, int direction)
    {
        stop();
        if(old == null || direction == 0) return;
        this.direction = Integer.signum(direction);
        leaving.setImage(old.image());
        leaving.setFitWidth(old.bounds().getWidth());
        leaving.setFitHeight(old.bounds().getHeight());
        leaving.setLayoutX(old.bounds().getMinX());
        leaving.setLayoutY(old.bounds().getMinY());
        overlay.setVisible(true);
        overlay.toFront();
        playing = true;
        startedAt = System.nanoTime();
        pulseScene = list.getScene();
        // The new rows are placed after layout, before the frame that would show them still.
        pulseScene.addPostLayoutPulseListener(layoutPass);
        paintLeaving();
        animation.start();
    }

    /** Shows the new round in place right away. */
    public void stop()
    {
        if(!playing) return;
        playing = false;
        animation.stop();
        if(pulseScene != null) pulseScene.removePostLayoutPulseListener(layoutPass);
        pulseScene = null;
        overlay.setVisible(false);
        leaving.setImage(null);
        for(Node row : rows.get())
        {
            row.setTranslateX(0);
            row.setOpacity(1);
        }
    }

    private double elapsed() { return (System.nanoTime() - startedAt) / 1_000_000.0; }

    private static double ease(double progress) { return 1 - (1 - progress) * (1 - progress); }

    /** Slides away and fades the picture of the page that was showing. */
    private void paintLeaving()
    {
        double progress = Math.clamp(elapsed() / DURATION_MILLIS, 0, 1);
        Node viewport = list.lookup(".clipped-container");
        if(viewport != null)
        {
            Bounds visible = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
            overlayClip.setX(visible.getMinX());
            overlayClip.setY(visible.getMinY());
            overlayClip.setWidth(visible.getWidth());
            overlayClip.setHeight(Math.max(visible.getHeight(), leaving.getFitHeight()));
        }
        leaving.setTranslateX(-direction * DISTANCE * ease(progress));
        leaving.setOpacity(1 - ease(Math.min(1, progress / OUTGOING_CLEARS)));
    }

    /** Slides the new page's rows in behind it, waiting a moment before they start to show. */
    private void paintRows()
    {
        if(!playing) return;
        double progress = Math.clamp(elapsed() / DURATION_MILLIS, 0, 1);
        double arrival = ease(progress);
        double shown = ease(Math.clamp((progress - INCOMING_SHOWS) / (1 - INCOMING_SHOWS), 0, 1));
        for(Node row : rows.get())
        {
            row.setTranslateX(direction * DISTANCE * (1 - arrival));
            row.setOpacity(shown);
        }
    }
}
