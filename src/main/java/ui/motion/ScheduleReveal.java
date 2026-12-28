package ui.motion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import model.Game;

/**
 * Reveals or clears the laid-out schedule with overlapping sweeps across its visible rows. The game log
 * uses it the same way for its table.
 */
public final class ScheduleReveal
{
    /** What the reveal needs from the view of a round: its games, row height, and the part of each row that moves. */
    public interface Rows
    {
        List<Game> items();
        double cellSize();
        void scrollTo(int index);
        /** The part of a shown row that sweeps in and out, or null for an empty row. */
        Node animated(IndexedCell<?> cell);
    }

    private static final double ROW_MILLIS = 310;
    private static final double SLOT_MILLIS = 150;
    private static final double ROW_STAGGER_MILLIS = 50;
    private static final double CLEAR_HEIGHT_DELAY_MILLIS = 150;
    private static final double MAX_GROWTH_FRAME_MILLIS = 50;
    private static final PseudoClass HIDE_SCROLLBARS = PseudoClass.getPseudoClass("hide-scrollbars");
    private static final Stop OPAQUE = new Stop(0, Color.WHITE);
    private static final Stop CLEAR = new Stop(1, Color.TRANSPARENT);

    private final Control list;
    private final Rows view;
    private final Runnable updateControls;
    private final List<Row> rows = new ArrayList<>();
    private final Timeline heightChange = new Timeline();
    private final Runnable prepare = this::prepareRows;
    private final Runnable anchorClear = this::keepClearScrollOffset;
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now) { paint(); }
    };
    private Scene pulseScene;
    private boolean clearing;
    private int firstPendingRow;
    private long lastFrame;
    // Milliseconds into the reveal. Clearing runs it backward to zero.
    private double playhead;
    private double targetHeight;
    private double clearStartHeight;
    private double clearStartPlayhead;
    private double clearScrollOffset;
    // Set only while the list is getting taller to fit the rows being revealed.
    private Growth growth;
    /** Holds the reveal at its start, rows hidden, until this reports it may go. */
    private BooleanSupplier held;

    public ScheduleReveal(ListView<Game> list, Runnable updateControls)
    {
        this(list, new Rows()
        {
            @Override public List<Game> items() { return list.getItems(); }
            @Override public double cellSize() { return list.getFixedCellSize(); }
            @Override public void scrollTo(int index) { list.scrollTo(index); }
            @Override public Node animated(IndexedCell<?> cell) { return cell instanceof ListCell<?> row ? row.getGraphic() : null; }
        }, updateControls);
    }

    /**
     * @param list The scrolling view of one round
     * @param view The games and rows in that view
     * @param updateControls Called when the reveal starts or stops, to update anything it disables
     */
    public ScheduleReveal(Control list, Rows view, Runnable updateControls)
    {
        this.list = list;
        this.view = view;
        this.updateControls = updateControls;
        targetHeight = list.getPrefHeight();
        heightChange.statusProperty().addListener((property, oldStatus, newStatus) -> updateScrollbars());
        list.sceneProperty().addListener((property, oldScene, newScene) -> {
            stop();
            heightChange.stop();
            list.setPrefHeight(targetHeight);
        });
        list.addEventFilter(InputEvent.ANY, event -> {
            // Let focus move out while blocking wheel, scrollbar, and keyboard scrolling.
            if(isPlaying() && !(event instanceof KeyEvent key && key.getCode() == KeyCode.TAB))
                event.consume();
            else if(heightChange.getStatus() == Animation.Status.RUNNING && event.getTarget() instanceof Node target)
            {
                for(Node node = target; node != null && node != list; node = node.getParent())
                {
                    if(node instanceof ScrollBar)
                    {
                        event.consume();
                        break;
                    }
                }
            }
        });
    }

    public boolean isPlaying() { return pulseScene != null; }
    public boolean isClearing() { return clearing; }

    private void updateScrollbars()
    {
        list.pseudoClassStateChanged(HIDE_SCROLLBARS, isPlaying() || heightChange.getStatus() == Animation.Status.RUNNING);
    }

    /**
     * Sets the list's height. It eases down to a smaller one and takes a taller one at once. A reveal that is
     * already growing the list ends first, and then the height eases either way.
     */
    public void resizeTo(double height)
    {
        if(growth != null)
        {
            if(height == targetHeight) return;
            if(lastFrame == 0)
            {
                // The round header and paginator can settle on the first layout.
                targetHeight = height;
                return;
            }
            stop();
            resizeHeight(height, true);
            return;
        }
        resizeHeight(height, false);
    }

    /** Follows a slot opening or closing at the same pace as the rows moving around it. */
    public void slideTo(double height)
    {
        resizeHeight(height, true, SLOT_MILLIS);
    }

    /** Glides to a height that changed for a reason outside the list, whether it is taller or shorter. */
    public void glideTo(double height)
    {
        resizeHeight(height, true);
    }

    private void resizeHeight(double height, boolean easeGrowth)
    {
        resizeHeight(height, easeGrowth, ROW_MILLIS);
    }

    /**
     * Moves the list to a new height
     * @param easeGrowth Whether to ease into a taller list as well as a shorter one
     */
    private void resizeHeight(double height, boolean easeGrowth, double millis)
    {
        if(clearing || (height == targetHeight
            && (heightChange.getStatus() == Animation.Status.RUNNING || list.getPrefHeight() == height))) return;

        double shownHeight = Math.max(list.getMinHeight(), list.getHeight());
        heightChange.stop();
        targetHeight = height;
        if((shownHeight <= height && !easeGrowth) || !isShowing())
        {
            list.setPrefHeight(height);
            return;
        }
        // A redraw can change the preferred size more than once before a new layout is visible.
        list.setPrefHeight(shownHeight);
        heightChange.getKeyFrames().setAll(new KeyFrame(Duration.millis(millis),
            new KeyValue(list.prefHeightProperty(), height, Interpolator.EASE_BOTH)));
        heightChange.playFromStart();
    }

    /** Sweeps in every game of the round. */
    public void play()
    {
        start(false, -1);
    }

    /**
     * Reveals the unfinished games, waiting with them hidden until something else has finished
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    public void playRemaining(int firstPendingRow, BooleanSupplier ready)
    {
        if(!isFullyVisible(firstPendingRow)) view.scrollTo(firstPendingRow);
        held = ready;
        start(false, firstPendingRow);
        if(!isPlaying()) held = null;
    }

    /** Sweeps the games away and empties the list. A reveal still under way turns around where it is. */
    public void playClear()
    {
        if(clearing) return;
        if(!isPlaying())
        {
            start(true, -1);
            return;
        }
        if(lastFrame == 0)
        {
            // A change before the reveal's first frame leaves nothing on screen to clear.
            stop();
            return;
        }
        if(growth != null)
        {
            finishGrowth();
            collectVisibleRows();
            playhead = Math.min(playhead, duration());
        }
        // Reverse from the last painted frame when setup changes during a reveal.
        clearing = true;
        holdClearHeight();
        clearStartPlayhead = playhead;
        rememberClearScrollOffset();
        lastFrame = System.nanoTime();
        paintRows();
        updateControls.run();
    }

    /**
     * Sets up a reveal or a clear, which begins once the rows have been laid out
     * @param firstPendingRow The first row to sweep in, or -1 for all of them
     */
    private void start(boolean clearing, int firstPendingRow)
    {
        Scene scene = list.getScene();
        if(isPlaying() || view.items().isEmpty() || scene == null
            || scene.getWindow() == null || !scene.getWindow().isShowing()) return;
        this.clearing = clearing;
        this.firstPendingRow = firstPendingRow;
        if(clearing) holdClearHeight();
        else
        {
            double shownHeight = Math.max(list.getMinHeight(), list.getHeight());
            if(targetHeight - shownHeight > 0.5)
            {
                growth = new Growth(shownHeight);
                heightChange.stop();
                list.setPrefHeight(shownHeight);
            }
        }
        lastFrame = 0;
        pulseScene = scene;
        updateScrollbars();
        // The virtualized rows are ready after layout, before the new schedule is rendered.
        pulseScene.addPostLayoutPulseListener(prepare);
        updateControls.run();
        animation.start();
        Platform.requestNextPulse();
    }

    /** Ends the animation at once and leaves the list as it would have finished. */
    public void stop()
    {
        held = null;
        if(!isPlaying()) return;
        pulseScene.removePostLayoutPulseListener(prepare);
        pulseScene.removePostLayoutPulseListener(anchorClear);
        if(growth != null)
        {
            finishGrowth();
            resizeHeight(targetHeight, true);
        }
        pulseScene = null;
        animation.stop();
        for(Row row : rows) row.restore();
        rows.clear();
        if(clearing)
        {
            clearing = false;
            view.items().clear();
            resizeTo(list.getMinHeight());
        }
        updateScrollbars();
        updateControls.run();
    }

    /** Runs after the first layout, once the rows exist, to choose those that take part and paint them at the start. */
    private void prepareRows()
    {
        if(growth != null && targetHeight <= growth.startHeight + 0.5)
        {
            finishGrowth();
            resizeHeight(targetHeight, false);
        }
        if(growth != null)
        {
            if(!growth.prepare())
            {
                stop();
                return;
            }
            pulseScene.removePostLayoutPulseListener(prepare);
            pulseScene.addPostLayoutPulseListener(growth.layout);
            playhead = 0;
            lastFrame = System.nanoTime();
            growth.paintVisibleRows();
            return;
        }
        collectVisibleRows();
        if(rows.isEmpty())
        {
            stop();
            return;
        }
        pulseScene.removePostLayoutPulseListener(prepare);
        playhead = clearing ? duration() : 0;
        if(clearing)
        {
            clearStartPlayhead = playhead;
            rememberClearScrollOffset();
        }
        lastFrame = System.nanoTime();
        paintRows();
    }

    /** Moves the sweep on by one frame, and ends it once every row is done. */
    private void paint()
    {
        if(lastFrame == 0) return;
        long now = System.nanoTime();
        double elapsed = (now - lastFrame) / 1_000_000.0;
        lastFrame = now;
        // A held reveal keeps its rows hidden in place until it is told to go.
        if(held != null)
        {
            if(held.getAsBoolean()) held = null;
            else elapsed = 0;
        }
        // Keep a slow first paint from jumping the panel straight to full height.
        if(growth != null) elapsed = Math.min(elapsed, MAX_GROWTH_FRAME_MILLIS);
        playhead += clearing ? -elapsed : elapsed;
        if(clearing) paintClearHeight();
        if(growth != null) growth.paintHeight();
        if(clearing ? playhead <= 0 : playhead >= duration())
        {
            stop();
            return;
        }
        if(growth == null) paintRows();
    }

    private double duration()
    {
        int count = growth == null ? rows.size() : growth.order.size();
        return ROW_MILLIS + (count - 1) * ROW_STAGGER_MILLIS;
    }

    private void finishGrowth()
    {
        pulseScene.removePostLayoutPulseListener(growth.layout);
        for(Row row : growth.graphics.values()) row.restore();
        growth = null;
    }

    private void holdClearHeight()
    {
        clearStartHeight = Math.max(list.getMinHeight(), list.getHeight());
        targetHeight = list.getMinHeight();
        heightChange.stop();
        list.setPrefHeight(clearStartHeight);
    }

    /** Closes the list up as its rows leave. */
    private void paintClearHeight()
    {
        double minimum = list.getMinHeight();
        if(clearStartHeight <= minimum || clearStartPlayhead <= 0) return;
        // Let the bottom matchup recede before the frame follows it upward.
        double delay = Math.min(CLEAR_HEIGHT_DELAY_MILLIS, clearStartPlayhead / 4);
        double fraction = Math.clamp((clearStartPlayhead - playhead - delay) / (clearStartPlayhead - delay), 0, 1);
        list.setPrefHeight(Interpolator.EASE_BOTH.interpolate(clearStartHeight, minimum, fraction));
    }

    private void rememberClearScrollOffset()
    {
        if(clearStartHeight <= list.getMinHeight() || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        clearScrollOffset = scrollOffset(flow);
        if(clearScrollOffset > 0.5) pulseScene.addPostLayoutPulseListener(anchorClear);
    }

    private void keepClearScrollOffset()
    {
        // VirtualFlow can pin the last row during a resize. Keep the top of the visible slice fixed.
        if(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)
        {
            double correction = clearScrollOffset - scrollOffset(flow);
            if(Math.abs(correction) > 0.5) flow.scrollPixels(correction);
        }
    }

    private double scrollOffset(VirtualFlow<?> flow)
    {
        Node viewport = flow.lookup(".clipped-container");
        var first = flow.getFirstVisibleCell();
        if(viewport == null || first == null) return 0;
        double viewportTop = viewport.localToScene(viewport.getLayoutBounds()).getMinY();
        double firstRowTop = first.localToScene(first.getLayoutBounds()).getMinY();
        return first.getIndex() * view.cellSize() + viewportTop - firstRowTop;
    }

    private boolean isShowing()
    {
        Scene scene = list.getScene();
        return scene != null && scene.getWindow() != null && scene.getWindow().isShowing()
            && list.getParent() != null && list.getParent().isVisible();
    }

    private void paintRows()
    {
        for(int index = 0; index < rows.size(); index++)
            rows.get(index).paint(Math.clamp((playhead - index * ROW_STAGGER_MILLIS) / ROW_MILLIS, 0, 1));
    }

    /** Finds the rows on screen that take part. A reveal of the remaining games leaves out those already played. */
    private void collectVisibleRows()
    {
        if(!(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        Node viewport = flow.lookup(".clipped-container");
        var first = flow.getFirstVisibleCell();
        var last = flow.getLastVisibleCell();
        if(viewport == null || first == null || last == null) return;
        Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
        for(int index = first.getIndex(); index <= last.getIndex(); index++)
        {
            if(!(flow.getVisibleCell(index) instanceof IndexedCell<?> cell)
                || !(cell.getItem() instanceof Game game) || view.animated(cell) == null) continue;
            if(firstPendingRow >= 0 && (index < firstPendingRow || game.getPlayed())) continue;
            Bounds bounds = cell.localToScene(cell.getLayoutBounds());
            if(bounds.intersects(visible) && bounds.getMinY() < visible.getMaxY()
                && bounds.getMaxY() > visible.getMinY())
                rows.add(new Row(view.animated(cell)));
        }
    }

    /** Whether a whole row is on screen, and still will be if the list is about to get shorter. */
    private boolean isFullyVisible(int index)
    {
        if(!(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return false;
        Node viewport = flow.lookup(".clipped-container");
        Node cell = flow.getVisibleCell(index);
        if(viewport == null || cell == null) return false;
        Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
        Bounds row = cell.localToScene(cell.getLayoutBounds());
        double heightReduction = Math.max(0, list.getHeight() - targetHeight);
        return row.getMinY() >= visible.getMinY() && row.getMaxY() <= visible.getMaxY() - heightReduction;
    }

    /** Reveals newly laid-out cells against the timing of the final viewport. */
    private final class Growth
    {
        private final double startHeight;
        private final Map<Integer, Integer> order = new HashMap<>();
        private final Map<Node, Row> graphics = new IdentityHashMap<>();
        private final Runnable layout = this::paintVisibleRows;
        private VirtualFlow<?> flow;
        private double offset;
        private double growFrom;
        private double growUntil;

        Growth(double startHeight) { this.startHeight = startHeight; }

        /**
         * Works out which rows will show at full height, and when the list should grow to fit them
         * @return False when there is nothing to reveal
         */
        boolean prepare()
        {
            if(!(list.lookup(".virtual-flow") instanceof VirtualFlow<?> visibleFlow)) return false;
            flow = visibleFlow;
            Node viewport = flow.lookup(".clipped-container");
            if(viewport == null) return false;
            double viewportHeight = viewport.getLayoutBounds().getHeight();
            double finalViewportHeight = viewportHeight + targetHeight - list.getHeight();
            double cellHeight = view.cellSize();
            int itemCount = view.items().size();
            offset = Math.clamp(scrollOffset(flow), 0, Math.max(0, itemCount * cellHeight - finalViewportHeight));
            int first = (int)(offset / cellHeight);
            int end = Math.min(itemCount, (int)Math.ceil((offset + finalViewportHeight) / cellHeight));
            int initiallyVisible = 0;
            for(int index = first; index < end; index++)
            {
                Game game = view.items().get(index);
                if(firstPendingRow >= 0 && (index < firstPendingRow || game.getPlayed())) continue;
                order.put(index, order.size());
                if((index + 1) * cellHeight <= offset + viewportHeight + 0.5) initiallyVisible++;
            }
            // Give the next row a little room before its light reaches the new edge.
            growFrom = Math.max(0, (initiallyVisible - 1) * ROW_STAGGER_MILLIS);
            growUntil = (order.size() - 1) * ROW_STAGGER_MILLIS + 170;
            return !order.isEmpty();
        }

        void paintHeight()
        {
            double progress = Math.clamp((playhead - growFrom) / (growUntil - growFrom), 0, 1);
            list.setPrefHeight(Interpolator.EASE_BOTH.interpolate(startHeight, targetHeight, progress));
        }

        /**
         * Paints each row now on screen at its own point in the sweep. Cells are reused as the list grows, so one
         * that now shows a game outside the sweep goes back to normal.
         */
        void paintVisibleRows()
        {
            // Hold the top of the final visible slice as the viewport grows.
            double correction = offset - scrollOffset(flow);
            if(Math.abs(correction) > 0.5) flow.scrollPixels(correction);
            var first = flow.getFirstVisibleCell();
            var last = flow.getLastVisibleCell();
            if(first == null || last == null) return;
            for(int index = first.getIndex(); index <= last.getIndex(); index++)
            {
                if(!(flow.getVisibleCell(index) instanceof IndexedCell<?> cell) || view.animated(cell) == null) continue;
                Node graphic = view.animated(cell);
                Integer step = order.get(index);
                if(step == null)
                {
                    Row previous = graphics.get(graphic);
                    if(previous != null) previous.restore();
                }
                else
                    graphics.computeIfAbsent(graphic, Row::new)
                        .paint(Math.clamp((playhead - step * ROW_STAGGER_MILLIS) / ROW_MILLIS, 0, 1));
            }
        }
    }

    /** The moving part of a row, with how it looked before so that it can be put back. */
    private record Row(Node graphic, Node originalClip, double opacity, double y, Rectangle mask)
    {
        Row(Node graphic)
        {
            this(graphic, graphic.getClip(), graphic.getOpacity(), graphic.getTranslateY(), new Rectangle());
        }

        /** Raises the row into place as it appears from left to right behind a soft edge. */
        void paint(double progress)
        {
            if(progress >= 1)
            {
                restore();
                return;
            }
            double settle = progress * progress * (3 - 2 * progress);
            graphic.setTranslateY(y + 5 * (1 - settle));
            graphic.setOpacity(opacity * settle);
            if(progress == 0) return;
            Bounds bounds = graphic.getLayoutBounds();
            double width = bounds.getWidth();
            double feather = Math.min(72, width * 0.27);
            if(feather <= 0) return;
            double sweep = progress * (2 - progress);
            double edge = bounds.getMinX() + (width + feather) * sweep;
            mask.setX(bounds.getMinX());
            mask.setY(bounds.getMinY());
            mask.setWidth(Math.min(width, edge - bounds.getMinX()));
            mask.setHeight(bounds.getHeight());
            mask.setFill(new LinearGradient(edge - feather, 0, edge, 0, false, CycleMethod.NO_CYCLE,
                OPAQUE, CLEAR));
            if(graphic.getClip() != mask) graphic.setClip(mask);
        }

        void restore()
        {
            graphic.setClip(originalClip);
            graphic.setOpacity(opacity);
            graphic.setTranslateY(y);
        }
    }
}
