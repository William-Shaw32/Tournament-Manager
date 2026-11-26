package utilities;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * A brief notice that rises in beside something the user tried to use, explains why it is unavailable,
 * and fades away on its own. The schedule uses it for a game locked by its score, and the bracket button
 * for a bracket too large to show.
 */
public final class FloatingNotice
{
    private final Pane root;
    private final Group layer = new Group();
    private final HBox box;
    private Timeline timeline;

    /**
     * @param root The window's root, which holds the notice above everything else
     * @param message What the notice says
     */
    public FloatingNotice(Pane root, String message)
    {
        this.root = root;
        layer.setManaged(false);
        layer.setAutoSizeChildren(false);
        layer.setMouseTransparent(true);
        Region spark = new Region();
        spark.getStyleClass().add("schedule-lock-spark");
        Label text = new Label(message);
        text.getStyleClass().add("schedule-lock-text");
        box = new HBox(8, spark, text);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("schedule-lock-notice");
        box.setManaged(false);
        box.setOpacity(0);
    }

    /**
     * Shows the notice just above or below something, kept inside the window
     * @param anchor What the notice is about, in scene coordinates
     * @param centreX Where the notice is centred across, in scene coordinates
     * @param below True to show it under the anchor rather than above it
     */
    public void show(Bounds anchor, double centreX, boolean below)
    {
        if(!root.getChildren().contains(layer)) root.getChildren().add(layer);
        if(timeline != null) timeline.stop();
        if(!layer.getChildren().contains(box)) layer.getChildren().add(box);
        layer.toFront();
        box.applyCss();
        double width = box.prefWidth(-1);
        double height = box.prefHeight(width);
        box.resize(width, height);
        box.layout();

        Bounds area = root.localToScene(root.getLayoutBounds());
        double y = below ? anchor.getMaxY() + 5 : anchor.getMinY() - height - 5;
        double x = centreX - width / 2;
        Point2D local = root.sceneToLocal(Math.clamp(x, area.getMinX() + 6, Math.max(area.getMinX() + 6, area.getMaxX() - width - 6)),
            Math.clamp(y, area.getMinY() + 6, Math.max(area.getMinY() + 6, area.getMaxY() - height - 6)));
        box.relocate(local.getX(), local.getY());
        double rise = below ? -5 : 5;
        timeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(box.opacityProperty(), box.getOpacity()),
                new KeyValue(box.translateYProperty(), rise)),
            new KeyFrame(Duration.millis(130), new KeyValue(box.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(box.translateYProperty(), 0, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.millis(2030), new KeyValue(box.opacityProperty(), 1)),
            new KeyFrame(Duration.millis(2250), new KeyValue(box.opacityProperty(), 0, Interpolator.EASE_IN)));
        timeline.setOnFinished(event -> layer.getChildren().remove(box));
        timeline.play();
    }

    /** Whether the notice is showing. */
    public boolean isShowing()
    {
        return layer.getChildren().contains(box);
    }
}
