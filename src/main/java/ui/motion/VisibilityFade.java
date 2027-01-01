package ui.motion;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Shows and hides a node with a quick fade rather than in a single frame. A hidden node keeps its place
 * in the layout as before, and turning it around partway through continues from where it got to.
 */
public final class VisibilityFade
{
    /** How long a fade takes, for anything that should wait for it. */
    public static final double FADE_MILLIS = 220;
    private static final Duration FADE = Duration.millis(FADE_MILLIS);
    private static final Object FADING = new Object();

    private VisibilityFade() {}

    /**
     * Fades a node in or out, doing nothing when it already shows the way it should
     * @param visible True to show the node, false to hide it
     */
    public static void show(Node node, boolean visible)
    {
        FadeTransition running = node.getProperties().get(FADING) instanceof FadeTransition fade ? fade : null;
        boolean showing = running == null ? node.isVisible() : running.getToValue() == 1;
        if(showing == visible) return;
        if(running != null) running.stop();
        if(node.getScene() == null || node.getScene().getWindow() == null || !node.getScene().getWindow().isShowing())
        {
            node.getProperties().remove(FADING);
            node.setVisible(visible);
            node.setOpacity(1);
            return;
        }
        if(visible && !node.isVisible()) node.setOpacity(0);
        node.setVisible(true);
        FadeTransition fade = new FadeTransition(FADE, node);
        fade.setToValue(visible ? 1 : 0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.setOnFinished(event -> {
            node.getProperties().remove(FADING);
            if(visible) return;
            node.setVisible(false);
            node.setOpacity(1);
        });
        node.getProperties().put(FADING, fade);
        fade.play();
    }
}
