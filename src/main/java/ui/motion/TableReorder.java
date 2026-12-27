package ui.motion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;

/**
 * Moves rows to their new places when a table is reordered: players in the standings after a game, or a
 * game in the game log after it is dragged to a new place in the schedule. The table is already in its new
 * order, so the rows are drawn from their old places: the moving row lifts out, and the space it leaves
 * shrinks as the space at its new place opens, keeping the table the same height.
 * @param <T> The kind of row
 */
public final class TableReorder<T>
{
    private static final double MOVE_MILLIS = 350;
    private static final double BETWEEN_MOVES_MILLIS = 40;
    private static final double LIFT_SCALE = 0.025;

    /** One row's trip from one table order to the next. */
    private record Move<T>(T item, List<T> from, List<T> to) {}

    private final Pane root;
    private final TableView<T> table;
    private final Group overlay = new Group();
    private final Rectangle overlayClip = new Rectangle();
    private final List<Move<T>> moves = new ArrayList<>();
    private final Map<T, ImageView> floaters = new IdentityHashMap<>();
    private final Map<T, Double> floaterOffsets = new IdentityHashMap<>();
    private final List<TableRow<?>> touched = new ArrayList<>();
    private final Runnable layoutPass = this::applyRows;
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now)
        {
            if(elapsed() >= endsAt()) finish();
        }
    };
    private List<T> finalOrder = List.of();
    /** For rows that all move at once: the order they start from, or null when rows move one at a time. */
    private List<T> startOrder;
    private Scene pulseScene;
    private long startedAt;
    private double delay;
    private final List<T> captureAttempted = new ArrayList<>();
    private boolean playing;

    public TableReorder(Pane root, TableView<T> table)
    {
        this.root = root;
        this.table = table;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        overlay.setClip(overlayClip);
        root.getChildren().add(overlay);
        // Any other change to the roster or its order ends the move at its final state.
        table.getItems().addListener((ListChangeListener<T>)change -> finish());
    }

    public boolean isPlaying() { return playing; }

    /**
     * Moves the loser and then the winner from their old places to their new ones
     * @param before The table order before the game
     * @param after The table order now on the table
     * @param delayMillis How long to wait before the first move
     * @return When the last move settles, measured from now, or 0 when no one moves
     */
    public double play(List<T> before, List<T> after, T loser, T winner, double delayMillis)
    {
        return play(before, after, List.of(loser, winner), delayMillis);
    }

    /**
     * Moves each of these rows in turn from its old place to its new one
     * @param before The table order before the change
     * @param after The table order now on the table
     * @param movers The rows that moved, in the order they travel
     * @param delayMillis How long to wait before the first move
     * @return When the last move settles, measured from now, or 0 when nothing moves
     */
    public double play(List<T> before, List<T> after, List<T> movers, double delayMillis)
    {
        finish();
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return 0;
        List<T> current = new ArrayList<>(before);
        for(T mover : movers)
        {
            int from = current.indexOf(mover);
            if(from < 0) return 0;
            List<T> next = new ArrayList<>(current);
            next.remove(mover);
            int to = 0;
            for(T other : next)
                if(after.indexOf(other) < after.indexOf(mover)) to++;
            next.add(to, mover);
            if(to != from) moves.add(new Move<>(mover, current, next));
            current = next;
        }
        // Only the rows named as movers can change places.
        if(moves.isEmpty() || !current.equals(after))
        {
            moves.clear();
            return 0;
        }
        finalOrder = new ArrayList<>(after);
        delay = delayMillis;
        captureAttempted.clear();
        playing = true;
        startedAt = System.nanoTime();
        pulseScene = scene;
        // Draw the old order before the new order is ever shown.
        pulseScene.addPostLayoutPulseListener(layoutPass);
        animation.start();
        Platform.requestNextPulse();
        return endsAt();
    }

    /**
     * Slides every row from its old place to its new one at the same time, for a re-sort where many rows
     * move at once, such as a shuffle. Rows pass each other without lifting out.
     * @param before The order before the change, of the rows still on the table
     * @param after The order now on the table, of the same rows
     * @param delayMillis How long to wait before the rows set off
     * @return When the rows settle, measured from now, or 0 when nothing moves
     */
    public double playTogether(List<T> before, List<T> after, double delayMillis)
    {
        finish();
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing() || before.equals(after)
            || before.size() != after.size() || !before.containsAll(after)) return 0;
        startOrder = new ArrayList<>(before);
        finalOrder = new ArrayList<>(after);
        delay = delayMillis;
        captureAttempted.clear();
        playing = true;
        startedAt = System.nanoTime();
        pulseScene = scene;
        pulseScene.addPostLayoutPulseListener(layoutPass);
        animation.start();
        Platform.requestNextPulse();
        return endsAt();
    }

    /**
     * Glides the table from one order to another. A row or two lift out one at a time as they do after a
     * game, while a larger re-sort slides every row together.
     * @param before The order shown before the change, which may include rows that have since left
     * @param after The order now on the table, which may include new rows
     */
    public void glide(List<T> before, List<T> after, double delayMillis)
    {
        List<T> from = new ArrayList<>(before);
        from.retainAll(after);
        List<T> to = new ArrayList<>(after);
        to.retainAll(from);
        if(from.equals(to)) return;
        List<T> movers = moversBetween(from, to);
        if(movers.size() <= 2) play(from, to, movers, delayMillis);
        else playTogether(from, to, delayMillis);
    }

    /** The fewest rows that need to move to turn one order into the other, in the order they arrive. */
    private static <T> List<T> moversBetween(List<T> from, List<T> to)
    {
        // The longest run of rows already in the right order can stay where it is.
        int count = from.size();
        int[] length = new int[count];
        int[] previous = new int[count];
        int best = -1;
        for(int i = 0; i < count; i++)
        {
            length[i] = 1;
            previous[i] = -1;
            for(int j = 0; j < i; j++)
                if(to.indexOf(from.get(j)) < to.indexOf(from.get(i)) && length[j] + 1 > length[i])
                {
                    length[i] = length[j] + 1;
                    previous[i] = j;
                }
            if(best < 0 || length[i] > length[best]) best = i;
        }
        Set<T> staying = Collections.newSetFromMap(new IdentityHashMap<>());
        for(int i = best; i >= 0; i = previous[i]) staying.add(from.get(i));
        return to.stream().filter(row -> !staying.contains(row)).toList();
    }

    /** Puts every row in its final place right away. */
    public void finish()
    {
        if(!playing) return;
        playing = false;
        startOrder = null;
        animation.stop();
        if(pulseScene != null) pulseScene.removePostLayoutPulseListener(layoutPass);
        pulseScene = null;
        for(Node node : table.lookupAll(".table-row-cell")) touched.add((TableRow<?>)node);
        for(TableRow<?> row : touched)
        {
            row.setTranslateY(0);
            row.setClip(null);
        }
        touched.clear();
        overlay.getChildren().clear();
        floaters.clear();
        floaterOffsets.clear();
        moves.clear();
    }

    private double elapsed() { return (System.nanoTime() - startedAt) / 1_000_000.0; }

    private double startOf(int move) { return delay + move * (MOVE_MILLIS + BETWEEN_MOVES_MILLIS); }

    private double endsAt() { return startOrder != null ? delay + MOVE_MILLIS : startOf(moves.size() - 1) + MOVE_MILLIS; }

    private static double ease(double progress) { return progress * progress * (3 - 2 * progress); }

    /** Where a row is drawn, measured in rows from the top of the table. */
    private double place(T item, double time)
    {
        if(startOrder != null)
        {
            double travel = ease(Math.clamp((time - delay) / MOVE_MILLIS, 0, 1));
            double from = startOrder.indexOf(item);
            return from + (finalOrder.indexOf(item) - from) * travel;
        }
        for(int index = 0; index < moves.size(); index++)
        {
            Move<T> move = moves.get(index);
            double progress = (time - startOf(index)) / MOVE_MILLIS;
            if(progress <= 0) return move.from().indexOf(item);
            if(progress < 1)
            {
                double travel = ease(progress);
                double from = move.from().indexOf(item);
                return from + (move.to().indexOf(item) - from) * travel;
            }
        }
        return finalOrder.indexOf(item);
    }

    /** The move under way at a time, or -1 between moves. */
    private int activeMove(double time)
    {
        for(int index = 0; index < moves.size(); index++)
        {
            double progress = (time - startOf(index)) / MOVE_MILLIS;
            if(progress > 0 && progress < 1) return index;
        }
        return -1;
    }

    /**
     * Draws every row where it has got to. The table already holds the final order, so each row is shifted
     * from its final place.
     */
    private void applyRows()
    {
        if(!playing || !(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        double time = elapsed();
        int active = activeMove(time);
        T lifted = active < 0 ? null : moves.get(active).item();
        // Each row is pictured as its move begins, after its new numbers have finished spinning in.
        if(lifted != null && !captureAttempted.contains(lifted))
        {
            captureAttempted.add(lifted);
            captureMover(moves.get(active));
        }
        double rowHeight = table.getFixedCellSize();
        for(Node node : table.lookupAll(".table-row-cell"))
        {
            if(!(node instanceof TableRow<?> row)) continue;
            if(!touched.contains(row)) touched.add(row);
            T item = row.isEmpty() ? null : itemOf(row);
            if(item == null || !finalOrder.contains(item))
            {
                row.setTranslateY(0);
                row.setClip(null);
                continue;
            }
            row.setTranslateY((place(item, time) - finalOrder.indexOf(item)) * rowHeight);
            // The lifted item's real row stays hidden while its picture travels above the table.
            if(item == lifted && floaters.containsKey(item)) row.setClip(new Rectangle(0, 0, 0, 0));
            else row.setClip(null);
        }
        paintFloaters(flow, time, active, rowHeight);
        Platform.requestNextPulse();
    }

    @SuppressWarnings("unchecked")
    private T itemOf(TableRow<?> row)
    {
        return (T)row.getItem();
    }

    /** Takes a picture of the row about to move, to carry above the table. */
    private void captureMover(Move<T> move)
    {
        if(!(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return;
        double scale = root.getScene().getWindow().getOutputScaleX();
        if(!(flow.getVisibleCell(table.getItems().indexOf(move.item())) instanceof TableRow<?> row)
            || row.getItem() != move.item()) return;
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        ImageView floater = new ImageView(row.snapshot(parameters, null));
        floater.setFitWidth(row.getWidth());
        floater.setFitHeight(row.getHeight());
        floater.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.rgb(3, 5, 18, 0.65), 0, 0.15, 0, 0));
        floater.setVisible(false);
        floaters.put(move.item(), floater);
        floaterOffsets.put(move.item(), row.localToScene(row.getLayoutBounds()).getMinX()
            - viewport.localToScene(viewport.getLayoutBounds()).getMinX());
        overlay.getChildren().add(floater);
        overlay.toFront();
    }

    /** Carries the moving row's picture along its path, lifted a little and kept inside the table. */
    private void paintFloaters(VirtualFlow<?> flow, double time, int active, double rowHeight)
    {
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return;
        Bounds visible = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
        overlayClip.setX(visible.getMinX());
        overlayClip.setY(visible.getMinY());
        overlayClip.setWidth(visible.getWidth());
        overlayClip.setHeight(visible.getHeight());
        var first = flow.getFirstVisibleCell();
        double scroll = first == null ? 0 : first.getIndex() * rowHeight - first.getLayoutY();
        for(int index = 0; index < moves.size(); index++)
        {
            T item = moves.get(index).item();
            ImageView floater = floaters.get(item);
            if(floater == null) continue;
            floater.setVisible(index == active);
            if(index != active) continue;
            double progress = (time - startOf(index)) / MOVE_MILLIS;
            // Rise at the start of the trip and settle at the end.
            double lift = progress < 0.2 ? ease(progress / 0.2) : progress > 0.8 ? ease((1 - progress) / 0.2) : 1;
            floater.setLayoutX(visible.getMinX() + floaterOffsets.get(item));
            // A row added alongside the moving ones shifts where each place sits in the table.
            double shift = table.getItems().indexOf(item) - finalOrder.indexOf(item);
            floater.setLayoutY(visible.getMinY() + (place(item, time) + shift) * rowHeight - scroll);
            floater.setScaleX(1 + LIFT_SCALE * lift);
            floater.setScaleY(1 + LIFT_SCALE * lift);
            DropShadow shadow = (DropShadow)floater.getEffect();
            shadow.setRadius(16 * lift);
            shadow.setOffsetY(5 * lift);
        }
    }
}
