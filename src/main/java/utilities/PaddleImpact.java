package utilities;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/** Expands three white rings at the point where the paddle strikes. */
final class PaddleImpact extends Transition
{
    private static final int RING_COUNT = 3;
    private static final double RING_MILLIS = 235;
    private static final double RING_DELAY_MILLIS = 36;
    private static final double DURATION_MILLIS = RING_MILLIS + (RING_COUNT - 1) * RING_DELAY_MILLIS;
    private static final double START_RADIUS = 3.5;
    private static final double END_RADIUS = 15;
    private final Circle[] rings = new Circle[RING_COUNT];

    /** Draws vector rings on the scene so they can extend beyond the hardware cursor. */
    static void playAt(Scene scene, Point2D point)
    {
        if(scene.getRoot() instanceof Pane root)
            new PaddleImpact(root, root.sceneToLocal(point)).play();
    }

    /** Adds an unmanaged overlay at a fixed location in the window. */
    private PaddleImpact(Pane root, Point2D centre)
    {
        Group layer = new Group();
        layer.setManaged(false);
        layer.setMouseTransparent(true);
        layer.setLayoutX(centre.getX());
        layer.setLayoutY(centre.getY());
        layer.setViewOrder(-1);
        layer.setEffect(new DropShadow(2.5, Color.rgb(9, 14, 26, 0.75)));
        for(int index = 0; index < rings.length; index++)
        {
            Circle ring = new Circle(START_RADIUS, Color.TRANSPARENT);
            ring.setStroke(Color.WHITE);
            rings[index] = ring;
            layer.getChildren().add(ring);
        }
        setCycleDuration(Duration.millis(DURATION_MILLIS));
        setInterpolator(Interpolator.LINEAR);
        setOnFinished(event -> root.getChildren().remove(layer));
        interpolate(0);
        root.getChildren().add(layer);
    }

    /** Staggers the rings and keeps their edges bright through most of the expansion. */
    @Override
    protected void interpolate(double fraction)
    {
        double elapsedMillis = fraction * DURATION_MILLIS;
        for(int index = 0; index < rings.length; index++)
        {
            Circle ring = rings[index];
            double life = (elapsedMillis - index * RING_DELAY_MILLIS) / RING_MILLIS;
            ring.setVisible(life >= 0 && life < 1);
            if(!ring.isVisible()) continue;

            double expansion = life * (1.2 - 0.2 * life);
            ring.setRadius(START_RADIUS + (END_RADIUS - START_RADIUS) * expansion);
            ring.setStrokeWidth(1.25 - 0.42 * life);
            double fade = Math.max(0, (life - 0.54) / 0.46);
            ring.setOpacity(1 - fade * fade);
        }
    }
}
