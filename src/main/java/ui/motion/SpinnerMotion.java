package ui.motion;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Crossfades a spinner's number when it changes. When the user steps it with the arrows or arrow keys,
 * the old number drifts out as the new one drifts in, upward when the value rises and downward when it
 * falls. The app can step it the same way when a value follows along with something. Any other value
 * the app sets crossfades in place with no direction.
 * The value itself changes immediately.
 */
public final class SpinnerMotion
{
    private static final Duration CHANGE = Duration.millis(140);
    /** A crossfade with no drift needs longer than a step to be seen at all. */
    private static final Duration FADE = Duration.millis(360);
    private static final double DRIFT_PER_FONT_SIZE = 0.24;
    private static final Object MOTION = new Object();

    private final Spinner<?> spinner;
    private final TextField editor;
    private Timeline timeline;
    private Text outgoing;
    private Text incoming;
    private boolean userChanging;
    private boolean stepping;

    private SpinnerMotion(Spinner<?> spinner)
    {
        this.spinner = spinner;
        this.editor = spinner.getEditor();
        editor.textProperty().addListener((property, before, after) -> changed(before, after));
        // Only the user's own steps spin. A press or key held repeats steps, so the mark lasts until release.
        spinner.addEventFilter(MouseEvent.MOUSE_PRESSED, event ->
            userChanging = event.getButton() == MouseButton.PRIMARY && onArrow(event.getTarget()));
        spinner.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> userChanging = false);
        spinner.addEventFilter(KeyEvent.KEY_PRESSED, event ->
            userChanging = event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN);
        spinner.addEventFilter(KeyEvent.KEY_RELEASED, event -> userChanging = false);
        // A press that opens a dialog never sees its release, so losing focus ends it too.
        spinner.focusedProperty().addListener((property, was, is) -> { if(!is) userChanging = false; });
        spinner.sceneProperty().addListener((property, before, scene) -> {
            if(scene != null) scene.windowProperty().addListener((windowProperty, old, window) -> {
                if(window != null) window.focusedProperty().addListener((focus, was, is) -> { if(!is) userChanging = false; });
            });
        });
    }

    /** Whether this target sits inside one of the spinner's arrow buttons. */
    private boolean onArrow(Object target)
    {
        for(Node node = target instanceof Node start ? start : null; node != null && node != spinner; node = node.getParent())
            if(node.getStyleClass().contains("increment-arrow-button") || node.getStyleClass().contains("decrement-arrow-button"))
                return true;
        return false;
    }

    /** Animates every number this spinner shows from now on. */
    public static void install(Spinner<?> spinner)
    {
        spinner.getProperties().put(MOTION, new SpinnerMotion(spinner));
    }

    /**
     * Makes a change the app makes spin in its direction, as if the user had stepped it, such as a
     * value that keeps following along with the roster
     * @param change Sets the spinner's new value
     */
    public static void spin(Spinner<?> spinner, Runnable change)
    {
        if(!(spinner.getProperties().get(MOTION) instanceof SpinnerMotion motion))
        {
            change.run();
            return;
        }
        boolean was = motion.stepping;
        motion.stepping = true;
        try { change.run(); }
        finally { motion.stepping = was; }
    }

    /** Shows the spinner's current number right away, without a change still in flight. */
    public static void settle(Spinner<?> spinner)
    {
        if(spinner.getProperties().get(MOTION) instanceof SpinnerMotion motion) motion.stop();
    }

    /**
     * Animates one number turning into another. A copy of the old one fades out over the field as the real one
     * fades in.
     */
    private void changed(String before, String after)
    {
        stop();
        Integer from = number(before);
        Integer to = number(after);
        // Only a shown number turning into another is animated. Clearing or filling the field is not.
        if(from == null || to == null || from.equals(to) || spinner.getScene() == null
            || !(spinner.getParent() instanceof Pane parent) || !(editor.lookup(".text") instanceof Text shown))
            return;
        boolean step = userChanging || stepping;
        double drift = step ? editor.getFont().getSize() * DRIFT_PER_FONT_SIZE * (to > from ? -1 : 1) : 0;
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
        Duration length = step ? CHANGE : FADE;
        Interpolator ease = step ? Interpolator.EASE_OUT : Interpolator.EASE_BOTH;
        timeline = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(outgoing.translateYProperty(), 0), new KeyValue(outgoing.opacityProperty(), 1),
                new KeyValue(clip.yProperty(), clip.getY())),
            new KeyFrame(length,
                new KeyValue(outgoing.translateYProperty(), drift, ease),
                new KeyValue(outgoing.opacityProperty(), 0, ease),
                new KeyValue(clip.yProperty(), clip.getY() - drift, ease),
                new KeyValue(incoming.translateYProperty(), 0, ease),
                new KeyValue(incoming.opacityProperty(), 1, ease)));
        timeline.setOnFinished(event -> stop());
        timeline.play();
    }

    /** Ends a change still in flight and leaves the new number in place. */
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
