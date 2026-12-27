package ui.motion;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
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
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.transform.Transform;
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
    /** A crossfade with no drift needs longer than a spin to be seen at all, matching the spinners. */
    private static final Duration FADE = Duration.millis(360);
    private static final Duration SLIDE = Duration.millis(240);
    private static final Duration APPEAR = Duration.millis(220);
    private static final double DRIFT_PER_FONT_SIZE = 0.24;
    private static final double SLIDE_PER_FONT_SIZE = 1.5;

    private final Pane root;
    private final Group overlay = new Group();
    private final Map<Text, Change> changes = new IdentityHashMap<>();
    private final Map<Node, FadeTransition> appearances = new IdentityHashMap<>();
    private boolean gameResult;

    /**
     * How the old text leaves and the new text arrives
     * @param handOff True to let the old text mostly clear before the new text shows, for similar wording
     */
    private record Motion(double driftX, double driftY, Duration duration, Node clipArea, boolean handOff)
    {
        Motion(double driftX, double driftY, Duration duration, Node clipArea) { this(driftX, driftY, duration, clipArea, false); }
    }

    /** @param root The window's root, which holds the moving text above everything else */
    public TextMotion(Pane root)
    {
        this.root = root;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        root.getChildren().add(overlay);
    }

    /**
     * Animates this label's number whenever it changes. It spins for a game result and crossfades for
     * anything else, such as being set up, reset, or recounted.
     */
    public void install(Labeled label)
    {
        label.textProperty().addListener((property, before, after) -> {
            if(isEmpty(before) && isEmpty(after) || before != null && before.equals(after)) return;
            Motion motion = isNumberChange(before, after) && gameResult ? spin(label, before, after)
                : crossfade(label);
            Text shown = textOf(label);
            Font font = shown == null ? null : shown.getFont();
            Paint fill = shown == null ? null : shown.getFill();
            afterLayout(label, () -> start(label, before, after, motion, font, fill));
        });
    }

    /**
     * Marks the number changes about to be shown as the result of a game, so they spin in their direction.
     * Everything else crossfades. The mark lasts until the changes have been laid out.
     */
    public void spinGameResult()
    {
        gameResult = true;
        afterLayout(root, () -> gameResult = false);
    }

    /**
     * Crossfades this label or button whenever its text changes from one wording to another. A button
     * changes quickly so it never feels slow to respond, while a label fades long enough to be seen.
     */
    public void installFade(Labeled label)
    {
        label.textProperty().addListener((property, before, after) -> {
            if(isEmpty(before) || isEmpty(after) || before.equals(after)) return;
            // The old wording keeps the look it had, even if its style changes along with the text.
            Text shown = textOf(label);
            Font font = shown == null ? null : shown.getFont();
            Paint fill = shown == null ? null : shown.getFill();
            Motion motion = label instanceof ButtonBase ? new Motion(0, 0, CHANGE, label) : crossfade(label);
            afterLayout(label, () -> start(label, before, after, motion, font, fill));
        });
    }

    /**
     * Shows a column of whole numbers that animate when that same row's value changes: a spin for a game
     * result and a crossfade otherwise. A recycled cell showing a different row does not animate.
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
            double drift = -Math.signum(direction) * distance;
            start(label, before, after, new Motion(drift, 0, drift == 0 ? FADE : SLIDE, area, true), null, null);
        });
    }

    /**
     * Crossfades a label or table cell whose wording and colour have just changed together, such as a
     * game's status. Call it right after the change, with how it read and was coloured before.
     */
    public void fadeChange(Labeled owner, String before, Paint beforeFill)
    {
        if(isEmpty(before) || before.equals(owner.getText())) return;
        String after = owner.getText();
        afterLayout(owner, () -> start(owner, before, after, crossfade(owner), null, beforeFill));
    }

    /**
     * Leaves a copy of a node fading away where it was, for something about to be hidden or emptied
     * all at once, such as a heading. Call it just before the node changes.
     */
    public void fadeOut(Node node)
    {
        Scene scene = node.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing() || !node.isVisible()) return;
        Bounds bounds = root.sceneToLocal(node.localToScene(node.getLayoutBounds()));
        if(bounds == null || bounds.getWidth() <= 0 || bounds.getHeight() <= 0) return;
        double scale = scene.getWindow().getOutputScaleX();
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        ImageView copy = new ImageView(node.snapshot(parameters, null));
        copy.setFitWidth(bounds.getWidth());
        copy.setFitHeight(bounds.getHeight());
        copy.relocate(bounds.getMinX(), bounds.getMinY());
        double opacity = 1;
        for(Node step = node; step != null && step != root; step = step.getParent()) opacity *= step.getOpacity();
        copy.setOpacity(opacity);
        overlay.getChildren().add(copy);
        overlay.toFront();
        FadeTransition leave = new FadeTransition(APPEAR, copy);
        leave.setToValue(0);
        leave.setInterpolator(Interpolator.EASE_IN);
        leave.setOnFinished(event -> overlay.getChildren().remove(copy));
        leave.play();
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
                    start(label, before, after, crossfade(label), null, null);
        });
    }

    /**
     * Animates a column's text whenever a row's own value changes. Cells are reused for other rows, so what each
     * row last showed is remembered by row rather than by cell
     * @param numbersSpin Whether a game result spins the numbers instead of crossfading them
     */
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
                if(before == null || before.equals(text)) return;
                // Only a game result spins. Removals, resets, and recounts crossfade.
                Motion motion = numbersSpin && gameResult && isNumberChange(before, text) ? spin(this, before, text)
                    : crossfade(this);
                afterLayout(this, () -> start(this, before, text, motion, null, null));
            }
        });
    }

    /** Fades the old text out and the new text in where they sit, with no drift. */
    private static Motion crossfade(Node area)
    {
        return new Motion(0, 0, FADE, area);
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

    /**
     * Moves a label from its old text to the new text it already holds, using copies drawn over the screen
     * @param beforeFont The old text's font, or null when it is the same as the new
     * @param beforeFill The old text's colour, or null when it is the same as the new
     */
    private void start(Labeled owner, String before, String after, Motion motion, Font beforeFont, Paint beforeFill)
    {
        String shownText = owner.getText() == null ? "" : owner.getText();
        if(owner.getScene() == null || !(after == null ? "" : after).equals(shownText) || !owner.isVisible()) return;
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
        // A number that appears or clears fades on its own, with nothing on the other side.
        Text incoming = isEmpty(after) ? null : copy(shown, after, opacity, null, null);
        Text outgoing = isEmpty(before) ? null : copy(shown, before, opacity, beforeFont, beforeFill);
        if(incoming == null && outgoing == null) return;
        double driftX = motion.driftX();
        double driftY = motion.driftY();
        List<KeyValue> values = new ArrayList<>();
        List<KeyFrame> handOff = new ArrayList<>();
        Duration length = motion.duration();
        // Quick changes settle fast. A long fade in place eases both ways so the change can be seen.
        Interpolator ease = length.equals(FADE) ? Interpolator.EASE_BOTH : Interpolator.EASE_OUT;
        if(outgoing != null)
        {
            // The old text keeps the same alignment as the field it sat in.
            double outgoingWidth = outgoing.getLayoutBounds().getWidth();
            HPos side = owner.getAlignment().getHpos();
            double outgoingX = side == HPos.LEFT ? lettering.getMinX()
                : side == HPos.RIGHT ? lettering.getMaxX() - outgoingWidth
                : lettering.getMinX() + (lettering.getWidth() - outgoingWidth) / 2;
            outgoing.relocate(outgoingX, lettering.getMinY() + (lettering.getHeight() - outgoing.getLayoutBounds().getHeight()) / 2);
            Rectangle outClip = clip(outgoing, area);
            overlay.getChildren().add(outgoing);
            values.addAll(List.of(
                new KeyValue(outgoing.translateXProperty(), driftX, ease),
                new KeyValue(outgoing.translateYProperty(), driftY, ease),
                new KeyValue(outClip.xProperty(), outClip.getX() - driftX, ease),
                new KeyValue(outClip.yProperty(), outClip.getY() - driftY, ease),
                new KeyValue(outgoing.opacityProperty(), 0, ease)));
            if(motion.handOff())
                handOff.add(new KeyFrame(length.multiply(0.55), new KeyValue(outgoing.opacityProperty(), 0, ease)));
        }
        if(incoming != null)
        {
            incoming.relocate(lettering.getMinX(), lettering.getMinY());
            Rectangle inClip = clip(incoming, area);
            overlay.getChildren().add(incoming);
            incoming.setTranslateX(-driftX);
            incoming.setTranslateY(-driftY);
            inClip.setX(inClip.getX() + driftX);
            inClip.setY(inClip.getY() + driftY);
            incoming.setOpacity(0);
            values.addAll(List.of(
                new KeyValue(incoming.translateXProperty(), 0, ease),
                new KeyValue(incoming.translateYProperty(), 0, ease),
                new KeyValue(inClip.xProperty(), inClip.getX() - driftX, ease),
                new KeyValue(inClip.yProperty(), inClip.getY() - driftY, ease),
                new KeyValue(incoming.opacityProperty(), opacity, ease)));
            if(motion.handOff())
                handOff.add(new KeyFrame(length.multiply(0.3), new KeyValue(incoming.opacityProperty(), 0)));
        }
        overlay.toFront();

        Change change = new Change(shown, outgoing, incoming);
        changes.put(shown, change);
        change.timeline = new Timeline(new KeyFrame(length, values.toArray(KeyValue[]::new)));
        change.timeline.getKeyFrames().addAll(handOff);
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

    /**
     * Makes a copy of the shown text that can move freely
     * @param font Its font, or null to keep the same one
     * @param fill Its colour, or null to keep the same one
     */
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
            if(outgoing != null) overlay.getChildren().remove(outgoing);
            if(incoming != null) overlay.getChildren().remove(incoming);
            shown.clipProperty().removeListener(keepHidden);
            if(shown.getClip() == hide) shown.setClip(skinClip);
        }
    }
}
