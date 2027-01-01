package ui.scoreboard;

import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableDoubleValue;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

/**
 * Keeps centred rows of controls a little away from something that reaches over the left of the panel. On most
 * screens they are already clear of it and stay where they are. On a narrow one they slide over just enough,
 * closing up the gaps between them if they have to, and slide back once it has gone.
 */
final class ButtonClearance
{
    /** The least space left beside the controls, a pixel over the gap between the panels to allow for rounding. */
    private static final double GAP = 16;
    private static final Duration SLIDE = Duration.millis(220);

    private final List<HBox> rows;
    private final ObservableDoubleValue edge;
    /** How far the rows have moved over, from 0 to 1. */
    private final DoubleProperty moved = new SimpleDoubleProperty();
    private Timeline slide;

    /**
     * @param rows The rows to keep clear
     * @param present Whether there is anything to keep clear of
     * @param edge How far across the window it reaches, in scene coordinates
     */
    ButtonClearance(List<HBox> rows, ObservableBooleanValue present, ObservableDoubleValue edge)
    {
        this.rows = rows;
        this.edge = edge;
        present.addListener((property, before, after) -> slideTo(after ? 1 : 0));
        edge.addListener((property, before, after) -> update());
        moved.addListener((property, before, after) -> update());
        for(HBox row : rows) row.widthProperty().addListener((property, before, after) -> update());
    }

    private void slideTo(double target)
    {
        if(slide != null) slide.stop();
        slide = new Timeline(new KeyFrame(SLIDE, new KeyValue(moved, target, Interpolator.EASE_BOTH)));
        slide.play();
    }

    private void update()
    {
        for(HBox row : rows)
        {
            double padding = moved.get() == 0 ? 0 : moved.get() * paddingFor(row);
            row.setPadding(new Insets(0, 0, 0, padding));
        }
    }

    /** The space needed on the left of a centred row for its first control to start far enough along. */
    private double paddingFor(HBox row)
    {
        double start = row.sceneToLocal(edge.get(), 0).getX() + GAP;
        double content = row.getChildren().stream().filter(Node::isManaged).mapToDouble(child -> child.prefWidth(-1)).sum();
        if(start <= 0) return 0;
        // Too narrow to stay centred in what is left, so the row fills it instead.
        if(row.getWidth() - start <= content) return start;
        return Math.max(0, 2 * start - row.getWidth() + content);
    }
}
