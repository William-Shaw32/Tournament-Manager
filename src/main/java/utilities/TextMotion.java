package utilities;

import java.util.IdentityHashMap;
import java.util.Map;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Bounds;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Animates text the app updates on its own. Whole numbers spin like the spinners: the old number drifts
 * out as the new one drifts in, upward when it rises and downward when it falls. Titles can slide sideways
 * in the direction the user moved, and other text simply crossfades in place. The shown value is always
 * the real one; this only draws the change over it.
 */
public final class TextMotion
{
    private static final Duration CHANGE = Duration.millis(140);
    private static final Duration SLIDE = Duration.millis(240);
    private static final Duration APPEAR = Duration.millis(220);
    private static final double DRIFT_PER_FONT_SIZE = 0.24;
    private static final double SLIDE_PER_FONT_SIZE = 1.5;

    private final StackPane root;
    private final Group overlay = new Group();
    private final Map<Text, Change> changes = new IdentityHashMap<>();
    private final Map<Node, FadeTransition> appearances = new IdentityHashMap<>();

    /**
     * How the old text leaves and the new text arrives
     * @param handOff True to let the old text mostly clear before the new text shows, for similar wording
     */
    private record Motion(double driftX, double driftY, Duration duration, Node clipArea, boolean handOff)
    {
        Motion(double driftX, double driftY, Duration duration, Node clipArea) { this(driftX, driftY, duration, clipArea, false); }
    }

    public TextMotion(StackPane root)
    {
        this.root = root;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        root.getChildren().add(overlay);
    }

    /** Spins this label's number whenever its text changes from one number to another. */
    public void install(Labeled label)
    {
        label.textProperty().addListener((property, before, after) -> {
            if(!isNumberChange(before, after)) return;
            Text shown = textOf(label);
            Font font = shown == null ? null : shown.getFont();
            Paint fill = shown == null ? null : shown.getFill();
            afterLayout(label, () -> start(label, before, after, spin(label, before, after), font, fill));
        });
    }

    /** Crossfades this label or button whenever its text changes from one wording to another. */
    public void installFade(Labeled label)
    {
        label.textProperty().addListener((property, before, after) -> {
            if(isEmpty(before) || isEmpty(after) || before.equals(after)) return;
            // The old wording keeps the look it had, even if its style changes along with the text.
            Text shown = textOf(label);
            Font font = shown == null ? null : shown.getFont();
            Paint fill = shown == null ? null : shown.getFill();
            afterLayout(label, () -> start(label, before, after, new Motion(0, 0, CHANGE, label), font, fill));
        });
    }

    /**
     * Shows a column of whole numbers, spinning a row's number when that same row's value changes.
     * A recycled cell showing a different row does not spin.
     */
    public <S> void install(TableColumn<S, Integer> column)
    {
        animateColumn(column, true);
    }

    /** Shows a column of values that crossfade when that same row's value changes. */
    public <S, T> void installFade(TableColumn<S, T> column)
    {
        animateColumn(column, false);
    }

    /**
     * Slides a title that has just changed, the old one leaving the way the user moved and the new one
     * following in behind it
     * @param before The title shown until now
     * @param direction Positive when moving forward, negative when moving back, 0 to crossfade
     */
    public void slide(Labeled label, String before, int direction)
    {
        String after = label.getText();
        if(isEmpty(before) || isEmpty(after) || before.equals(after)) return;
        afterLayout(label, () -> {
            Text shown = textOf(label);
            double distance = shown == null ? 0 : shown.getFont().getSize() * SLIDE_PER_FONT_SIZE;
            Node area = label.getParent() == null ? label : label.getParent();
            start(label, before, after, new Motion(-Math.signum(direction) * distance, 0, SLIDE, area, true), null, null);
        });
    }

    /** Fades a node in from nothing, such as a heading that has just appeared. */
    public void fadeIn(Node node)
    {
        FadeTransition previous = appearances.remove(node);
        if(previous != null) previous.stop();
        FadeTransition appear = new FadeTransition(APPEAR, node);
        appear.setFromValue(0);
        appear.setToValue(1);
        appear.setInterpolator(Interpolator.EASE_OUT);
        appear.setOnFinished(event -> appearances.remove(node));
        appearances.put(node, appear);
        appear.play();
    }

    /**
     * Crossfades every label inside a container that now reads the new text, such as a renamed player
     * appearing in several places. Runs once the container has been laid out with the new text.
     */
    public void fadeText(Node container, String before, String after)
    {
        if(isEmpty(before) || isEmpty(after) || before.equals(after)) return;
        afterLayout(container, () -> {
            for(Node node : container.lookupAll(".label"))
                if(node instanceof Labeled label && after.equals(label.getText()))
                    start(label, before, after, new Motion(0, 0, CHANGE, label), null, null);
        });
    }

    private <S, T> void animateColumn(TableColumn<S, T> column, boolean numbersSpin)
    {
        Map<Object, String> shownByRow = new IdentityHashMap<>();
        column.setCellFactory(table -> new TableCell<>()
        {
            @Override
            protected void updateItem(T value, boolean empty)
            {
                super.updateItem(value, empty);
                String text = empty || value == null ? null : value.toString();
                setText(text);
                Object row = getTableRow() == null ? null : getTableRow().getItem();
                if(empty || row == null || text == null) return;
                String before = shownByRow.put(row, text);
                if(before == null || before.equals(text) || (numbersSpin && !isNumberChange(before, text))) return;
                Motion motion = numbersSpin ? null : new Motion(0, 0, CHANGE, this);
                afterLayout(this, () -> start(this, before, text, motion == null ? spin(this, before, text) : motion, null, null));
            }
        });
    }

    private static Motion spin(Labeled owner, String before, String after)
    {
        Text shown = textOf(owner);
        double size = shown == null ? 12 : shown.getFont().getSize();
        double drift = size * DRIFT_PER_FONT_SIZE * (Integer.parseInt(after.trim()) > Integer.parseInt(before.trim()) ? -1 : 1);
        return new Motion(0, drift, CHANGE, owner);
    }

    /** Waits until the new text has been laid out, then starts before it is first drawn. */
    private void afterLayout(Node owner, Runnable action)
    {
        Scene scene = owner.getScene() != null ? owner.getScene() : root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return;
        Runnable once = new Runnable()
        {
            @Override public void run()
            {
                scene.removePostLayoutPulseListener(this);
                action.run();
            }
        };
        scene.addPostLayoutPulseListener(once);
        Platform.requestNextPulse();
    }

    private void start(Labeled owner, String before, String after, Motion motion, Font beforeFont, Paint beforeFill)
    {
        if(owner.getScene() == null || !after.equals(owner.getText()) || !owner.isVisible()) return;
        Text shown = textOf(owner);
        if(shown == null) return;
        Change previous = changes.remove(shown);
        if(previous != null) previous.end();

        Bounds area = root.sceneToLocal(motion.clipArea().localToScene(motion.clipArea().getLayoutBounds()));
        Bounds lettering = root.sceneToLocal(shown.localToScene(shown.getLayoutBounds()));
        if(area == null || lettering == null || area.getWidth() <= 0) return;
        double opacity = shown.getOpacity();
        for(Parent parent = shown.getParent(); parent != null && parent != root; parent = parent.getParent())
            opacity *= parent.getOpacity();
        Text incoming = copy(shown, after, opacity, null, null);
        Text outgoing = copy(shown, before, opacity, beforeFont, beforeFill);
        incoming.relocate(lettering.getMinX(), lettering.getMinY());
        // The old text keeps the same alignment as the field it sat in.
        double outgoingWidth = outgoing.getLayoutBounds().getWidth();
        HPos side = owner.getAlignment().getHpos();
        double outgoingX = side == HPos.LEFT ? lettering.getMinX()
            : side == HPos.RIGHT ? lettering.getMaxX() - outgoingWidth
            : lettering.getMinX() + (lettering.getWidth() - outgoingWidth) / 2;
        outgoing.relocate(outgoingX, lettering.getMinY() + (lettering.getHeight() - outgoing.getLayoutBounds().getHeight()) / 2);
        double driftX = motion.driftX();
        double driftY = motion.driftY();
        Rectangle outClip = clip(outgoing, area);
        Rectangle inClip = clip(incoming, area);
        overlay.getChildren().addAll(outgoing, incoming);
        overlay.toFront();

        Change change = new Change(shown, outgoing, incoming);
        changes.put(shown, change);
        incoming.setTranslateX(-driftX);
        incoming.setTranslateY(-driftY);
        inClip.setX(inClip.getX() + driftX);
        inClip.setY(inClip.getY() + driftY);
        incoming.setOpacity(0);
        Duration length = motion.duration();
        change.timeline = new Timeline(
            new KeyFrame(motion.duration(),
                new KeyValue(outgoing.translateXProperty(), driftX, Interpolator.EASE_OUT),
                new KeyValue(outgoing.translateYProperty(), driftY, Interpolator.EASE_OUT),
                new KeyValue(outClip.xProperty(), outClip.getX() - driftX, Interpolator.EASE_OUT),
                new KeyValue(outClip.yProperty(), outClip.getY() - driftY, Interpolator.EASE_OUT),
                new KeyValue(outgoing.opacityProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(incoming.translateXProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(incoming.translateYProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(inClip.xProperty(), inClip.getX() - driftX, Interpolator.EASE_OUT),
                new KeyValue(inClip.yProperty(), inClip.getY() - driftY, Interpolator.EASE_OUT),
                new KeyValue(incoming.opacityProperty(), opacity, Interpolator.EASE_OUT)));
        if(motion.handOff())
            change.timeline.getKeyFrames().addAll(
                new KeyFrame(length.multiply(0.55), new KeyValue(outgoing.opacityProperty(), 0, Interpolator.EASE_OUT)),
                new KeyFrame(length.multiply(0.3), new KeyValue(incoming.opacityProperty(), 0)));
        Text field = shown;
        change.timeline.setOnFinished(event -> {
            if(changes.get(field) == change) changes.remove(field);
            change.end();
        });
        change.timeline.play();
    }

    private static Text textOf(Labeled owner)
    {
        Text shown = null;
        for(Node node : owner.getChildrenUnmodifiable())
            if(node instanceof Text text) shown = text;
        return shown;
    }

    private static Text copy(Text shown, String content, double opacity, Font font, Paint fill)
    {
        Text copy = new Text(content);
        copy.setFont(font == null ? shown.getFont() : font);
        Paint colour = fill == null ? shown.getFill() : fill;
        copy.setFill(colour == null ? Color.WHITE : colour);
        copy.setEffect(shown.getEffect());
        copy.setTextOrigin(VPos.TOP);
        copy.setOpacity(opacity);
        copy.setManaged(false);
        return copy;
    }

    /** Keeps moving text inside the area it belongs to. */
    private static Rectangle clip(Text text, Bounds area)
    {
        Rectangle clip = new Rectangle(area.getMinX() - text.getLayoutX(), area.getMinY() - text.getLayoutY(),
            area.getWidth(), area.getHeight());
        text.setClip(clip);
        return clip;
    }

    private static boolean isEmpty(String text) { return text == null || text.isBlank(); }

    private static boolean isNumberChange(String before, String after)
    {
        Integer from = number(before);
        Integer to = number(after);
        return from != null && to != null && !from.equals(to);
    }

    private static Integer number(String text)
    {
        if(isEmpty(text)) return null;
        try { return Integer.parseInt(text.trim()); }
        catch(NumberFormatException exception) { return null; }
    }

    /** One text change in flight. The real text stays hidden until it ends. */
    private final class Change
    {
        private final Text shown;
        private final Rectangle hide = new Rectangle(0, 0, 0, 0);
        private final Text outgoing;
        private final Text incoming;
        // A label's skin can set its own clip on the text during layout. Keep it for afterwards.
        private final InvalidationListener keepHidden = property -> holdHidden();
        private Node skinClip;
        private Timeline timeline;

        Change(Text shown, Text outgoing, Text incoming)
        {
            this.shown = shown;
            this.outgoing = outgoing;
            this.incoming = incoming;
            skinClip = shown.getClip();
            shown.setClip(hide);
            shown.clipProperty().addListener(keepHidden);
        }

        private void holdHidden()
        {
            if(shown.getClip() == hide) return;
            skinClip = shown.getClip();
            shown.setClip(hide);
        }

        void end()
        {
            if(timeline != null) timeline.stop();
            overlay.getChildren().removeAll(outgoing, incoming);
            shown.clipProperty().removeListener(keepHidden);
            if(shown.getClip() == hide) shown.setClip(skinClip);
        }
    }
}
