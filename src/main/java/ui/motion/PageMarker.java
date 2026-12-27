package ui.motion;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Pagination;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Slides the bright marker on the round pages from the page that was shown to the new one. While it
 * moves, every page number looks plain and the marker carries the selected look across them. When the
 * numbers themselves shift to a new set, the marker simply lands on the new page.
 */
public final class PageMarker
{
    private static final Duration SLIDE = Duration.millis(280);
    private static final PseudoClass MOVING = PseudoClass.getPseudoClass("marker-moving");
    private static final Color INK = Color.web("#2b2518");
    private static final LinearGradient SELECTED = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
        new Stop(0, Color.web("#fff3c5")), new Stop(1, Color.web("#e8c168")));
    private static final double RADIUS = 5;

    private final Pane root;
    private final Pagination pages;
    private final Group overlay = new Group();
    /** The opening the selected look shows through. Each slide has its own, since a shape clips only one node. */
    private Rectangle window = new Rectangle();
    private Timeline slide;

    public PageMarker(Pane root, Pagination pages)
    {
        this.root = root;
        this.pages = pages;
        overlay.setManaged(false);
        overlay.setMouseTransparent(true);
        root.getChildren().add(overlay);
        pages.currentPageIndexProperty().addListener((property, before, after) ->
            moved(before.intValue(), after.intValue()));
    }

    /**
     * Changes how many pages there are. When the row of page numbers is showing, the old numbers fade
     * away as the new ones fade in, rather than popping in or out.
     */
    public static void setPageCount(Pagination pages, int count, TextMotion motion)
    {
        if(pages.getPageCount() == count) return;
        Node numbers = pages.lookup(".control-box");
        boolean showing = numbers != null && pages.getScene() != null && pages.isVisible()
            && pages.getParent() != null && pages.getParent().isVisible();
        if(showing) motion.fadeOut(numbers);
        pages.setPageCount(count);
        // The pagination can build a fresh row of numbers for the new count, so the one there now fades in.
        Node fresh = pages.lookup(".control-box");
        if(showing && fresh != null) motion.fadeIn(fresh);
    }

    /** Whether the marker is still on its way to the new page. */
    public boolean isPlaying()
    {
        return slide != null;
    }

    /** Slides the marker from the page that was showing to the new one. */
    private void moved(int from, int to)
    {
        // A slide still in flight carries on from where the marker has got to.
        Bounds start = slide != null ? new javafx.geometry.BoundingBox(window.getX(), window.getY(),
            window.getWidth(), window.getHeight()) : null;
        if(slide == null && from >= 0) start = boundsOf(from);
        stop();
        if(start == null || pages.getScene() == null || !pages.isVisible()) return;
        Bounds origin = start;
        pages.pseudoClassStateChanged(MOVING, true);
        afterLayout(() -> begin(origin, to));
    }

    /** Starts the slide once the new page's number has been laid out. */
    private void begin(Bounds origin, int to)
    {
        Bounds target = boundsOf(to);
        List<ToggleButton> numbers = numbers();
        if(target == null || numbers.isEmpty() || pages.getCurrentPageIndex() != to)
        {
            settle();
            return;
        }
        // The selected look laid across every number, seen only through the moving window.
        Bounds row = null;
        Group look = new Group();
        for(ToggleButton number : numbers)
        {
            Bounds shown = toRoot(number);
            if(shown == null) continue;
            row = row == null ? shown : union(row, shown);
            Text label = new Text(number.getText());
            Font font = number.getFont();
            label.setFont(Font.font(font.getFamily(), FontWeight.BOLD, font.getSize()));
            label.setFill(INK);
            label.setTextOrigin(VPos.CENTER);
            label.relocate(0, 0);
            label.setLayoutX(shown.getCenterX() - label.getLayoutBounds().getWidth() / 2);
            label.setLayoutY(shown.getCenterY());
            look.getChildren().add(label);
        }
        if(row == null)
        {
            settle();
            return;
        }
        Rectangle light = new Rectangle(row.getMinX(), target.getMinY(), row.getWidth(), target.getHeight());
        light.setFill(SELECTED);
        look.getChildren().addFirst(light);
        window = new Rectangle(origin.getMinX(), target.getMinY(), origin.getWidth(), target.getHeight());
        window.setArcWidth(RADIUS * 2);
        window.setArcHeight(RADIUS * 2);
        look.setClip(window);
        overlay.getChildren().setAll(look);
        overlay.toFront();

        slide = new Timeline(new KeyFrame(SLIDE,
            new KeyValue(window.xProperty(), target.getMinX(), Interpolator.SPLINE(0.4, 0, 0.2, 1)),
            new KeyValue(window.widthProperty(), target.getWidth(), Interpolator.SPLINE(0.4, 0, 0.2, 1))));
        slide.setOnFinished(event -> settle());
        slide.play();
    }

    /** Hands the selected look back to the real page number and lifts the marker in the same frame. */
    private void settle()
    {
        slide = null;
        pages.pseudoClassStateChanged(MOVING, false);
        if(overlay.getChildren().isEmpty()) return;
        afterLayout(() -> {
            if(slide == null) overlay.getChildren().clear();
        });
    }

    private void stop()
    {
        if(slide != null) slide.stop();
        slide = null;
        overlay.getChildren().clear();
        pages.pseudoClassStateChanged(MOVING, false);
    }

    /** Where this page's number sits, or null when its number is not among those shown. */
    private Bounds boundsOf(int page)
    {
        String label = Integer.toString(page + 1);
        for(ToggleButton number : numbers())
            if(label.equals(number.getText())) return toRoot(number);
        return null;
    }

    private List<ToggleButton> numbers()
    {
        List<ToggleButton> numbers = new ArrayList<>();
        for(Node node : pages.lookupAll(".number-button"))
            if(node instanceof ToggleButton number && number.isVisible()) numbers.add(number);
        return numbers;
    }

    private Bounds toRoot(Node node)
    {
        Bounds shown = root.sceneToLocal(node.localToScene(node.getLayoutBounds()));
        return shown == null || shown.getWidth() <= 0 ? null : shown;
    }

    private static Bounds union(Bounds a, Bounds b)
    {
        double minX = Math.min(a.getMinX(), b.getMinX());
        double minY = Math.min(a.getMinY(), b.getMinY());
        return new javafx.geometry.BoundingBox(minX, minY,
            Math.max(a.getMaxX(), b.getMaxX()) - minX, Math.max(a.getMaxY(), b.getMaxY()) - minY);
    }

    /** Runs an action once the next layout is done. */
    private void afterLayout(Runnable action)
    {
        Scene scene = pages.getScene();
        if(scene == null)
        {
            action.run();
            return;
        }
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
}
