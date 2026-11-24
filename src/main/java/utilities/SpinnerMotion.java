package utilities;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Crossfades a spinner's number when it changes. The old number drifts out as the new one drifts in,
 * upward when the value rises and downward when it falls. The value itself changes immediately.
 */
public final class SpinnerMotion
{
    private static final Duration CHANGE = Duration.millis(140);
    private static final double DRIFT_PER_FONT_SIZE = 0.24;
    private static final Object MOTION = new Object();

    private final Spinner<?> spinner;
    private final TextField editor;
    private Timeline timeline;
    private Text outgoing;
    private Text incoming;

    private SpinnerMotion(Spinner<?> spinner)
    {
        this.spinner = spinner;
        this.editor = spinner.getEditor();
        editor.textProperty().addListener((property, before, after) -> changed(before, after));
    }

    /** Animates every number this spinner shows from now on. */
    public static void install(Spinner<?> spinner)
    {
        spinner.getProperties().put(MOTION, new SpinnerMotion(spinner));
    }

    /** Shows the spinner's current number right away, without a change still in flight. */
    public static void settle(Spinner<?> spinner)
    {
        if(spinner.getProperties().get(MOTION) instanceof SpinnerMotion motion) motion.stop();
    }

    private void changed(String before, String after)
    {
        stop();
        Integer from = number(before);
        Integer to = number(after);
        // Only a shown number turning into another is animated. Clearing or filling the field is not.
        if(from == null || to == null || from.equals(to) || spinner.getScene() == null
            || !(spinner.getParent() instanceof Pane parent) || !(editor.lookup(".text") instanceof Text shown))
            return;
        double drift = editor.getFont().getSize() * DRIFT_PER_FONT_SIZE * (to > from ? -1 : 1);
        Bounds field = parent.sceneToLocal(editor.localToScene(editor.getLayoutBounds()));
        Bounds lettering = parent.sceneToLocal(shown.localToScene(shown.getLayoutBounds()));

        outgoing = new Text(before);
        outgoing.setFont(editor.getFont());
        Paint fill = shown.getFill();
        outgoing.setFill(fill == null ? Color.WHITE : fill);
        outgoing.setEffect(shown.getEffect());
        outgoing.setTextOrigin(VPos.TOP);
        outgoing.setManaged(false);
        outgoing.setMouseTransparent(true);
        double width = outgoing.getLayoutBounds().getWidth();
        outgoing.relocate(field.getCenterX() - width / 2, lettering.getMinY());
        // Keep the old number inside the field as it drifts away.
        Rectangle clip = new Rectangle(field.getMinX() - outgoing.getLayoutX(), field.getMinY() - outgoing.getLayoutY(),
            field.getWidth(), field.getHeight());
        outgoing.setClip(clip);
        parent.getChildren().add(outgoing);

        incoming = shown;
        incoming.setTranslateY(-drift);
        incoming.setOpacity(0);
        timeline = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(outgoing.translateYProperty(), 0), new KeyValue(outgoing.opacityProperty(), 1),
                new KeyValue(clip.yProperty(), clip.getY())),
            new KeyFrame(CHANGE,
                new KeyValue(outgoing.translateYProperty(), drift, Interpolator.EASE_OUT),
                new KeyValue(outgoing.opacityProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(clip.yProperty(), clip.getY() - drift, Interpolator.EASE_OUT),
                new KeyValue(incoming.translateYProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(incoming.opacityProperty(), 1, Interpolator.EASE_OUT)));
        timeline.setOnFinished(event -> stop());
        timeline.play();
    }

    private void stop()
    {
        if(timeline != null) timeline.stop();
        timeline = null;
        if(outgoing != null && outgoing.getParent() instanceof Pane parent) parent.getChildren().remove(outgoing);
        outgoing = null;
        if(incoming != null)
        {
            incoming.setTranslateY(0);
            incoming.setOpacity(1);
        }
        incoming = null;
    }

    private static Integer number(String text)
    {
        if(text == null || text.isBlank()) return null;
        try { return Integer.parseInt(text.trim()); }
        catch(NumberFormatException exception) { return null; }
    }
}
