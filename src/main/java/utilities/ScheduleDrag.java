package utilities;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import data_classes.Game;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Lets a schedule row be lifted out of the list while the remaining rows open a real slot for it.
 * The list holds the preview order during a drag. The schedule changes only when the game is dropped.
 */
public final class ScheduleDrag
{
    private static final double DRAG_THRESHOLD = 4;
    private static final double LIFT_MILLIS = 110;
    private static final double SETTLE_MILLIS = 170;
    private static final double ROW_EASE_MILLIS = 38;
    private static final double LIFT_SCALE = 0.03;
    private static final double ENTER_MARGIN = 8;
    private static final double LEAVE_MARGIN = 24;
    private static final double SCROLL_EDGE = 30;
    private static final double SCROLL_SPEED = 420;
    private static final String BLOCKED_MESSAGE = "Locked while this game has a score";
    private static final PseudoClass REORDERING = PseudoClass.getPseudoClass("reordering");

    private enum State { IDLE, ARMED, HELD, SETTLING }

    private final ListView<Game> list;
    private final StackPane root;
    private final DragDropUtilities.CellRenderer<Game> renderer;
    private final Function<Game, Color> accent;
    private final DragDropUtilities.ReorderGameHandler reorder;
    private final AtomicBoolean enabled;
    private final BooleanSupplier busy;
    private final BooleanSupplier scoreActive;
    private final AtomicInteger currentGameIndex;
    private final AtomicInteger displayedRoundStart;
    private final Runnable slotsChanged;

    private final ObjectProperty<Game> held = new SimpleObjectProperty<>();
    private final Group overlay = new Group();
    private final DropShadow liftShadow = new DropShadow(BlurType.GAUSSIAN, Color.rgb(3, 5, 18, 0.66), 0, 0.16, 0, 0);
    private final Map<Game, Double> rowOffsets = new IdentityHashMap<>();
    private final Runnable paintRows = this::paintRows;
    private final EventHandler<MouseEvent> sceneDragged = this::sceneDragged;
    private final EventHandler<MouseEvent> sceneReleased = this::sceneReleased;
    private final EventHandler<KeyEvent> sceneKey = this::sceneKey;
    private final ChangeListener<Boolean> windowFocus = (property, was, focused) -> {
        if(!focused && this.state == State.HELD) returnToOrigin();
    };
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now) { frame(now); }
    };

    private State state = State.IDLE;
    private Game armedGame;
    private ListCell<?> armedCell;
    private double pressX;
    private double pressY;
    private StackPane floater;
    private HBox notice;
    private Timeline noticeTimeline;
    private Timeline shake;
    private Node shakenRow;
    private Scene dragScene;
    private Window dragWindow;
    private Cursor sceneCursor;
    private List<Game> originalOrder = List.of();
    private int origin;
    private int slot;
    private int firstOpenSlot;
    private int scoreLockedRow = -1;
    private boolean warned;
    private boolean committing;
    private double grabX;
    private double grabY;
    private double pointerX;
    private double pointerY;
    private double rowWidth;
    private long lastFrame;
    private long startedAt;
    private double settleFromX;
    private double settleFromY;
    private double settleFromWidth;
    private double settleLift;

    ScheduleDrag(ListView<Game> list, StackPane root, DragDropUtilities.CellRenderer<Game> renderer,
        Function<Game, Color> accent, DragDropUtilities.ReorderGameHandler reorder, AtomicBoolean enabled,
        BooleanSupplier busy, BooleanSupplier scoreActive, AtomicInteger currentGameIndex,
        AtomicInteger displayedRoundStart, Runnable slotsChanged)
    {
        this.list = list;
        this.root = root;
        this.renderer = renderer;
        this.accent = accent;
        this.reorder = reorder;
        this.enabled = enabled;
        this.busy = busy;
        this.scoreActive = scoreActive;
        this.currentGameIndex = currentGameIndex;
        this.displayedRoundStart = displayedRoundStart;
        this.slotsChanged = slotsChanged;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        root.getChildren().add(overlay);
        list.addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        list.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::armedDrag);
        list.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if(state == State.ARMED) disarm();
        });
        list.sceneProperty().addListener((property, oldScene, newScene) -> interrupt());
    }

    /** The game whose row is currently an open slot. */
    ReadOnlyObjectProperty<Game> heldGameProperty() { return held; }

    /** Ends any drag immediately, restoring the previous order if it was not dropped. */
    public void interrupt()
    {
        if(committing) return;
        if(state == State.ARMED) disarm();
        else if(state == State.HELD)
        {
            list.getItems().setAll(originalOrder);
            finish();
            slotsChanged.run();
        }
        else if(state == State.SETTLING) finish();
    }

    private void disarm()
    {
        state = State.IDLE;
        armedGame = null;
        armedCell = null;
    }

    private void pressed(MouseEvent event)
    {
        if(state == State.SETTLING) finish();
        if(state != State.IDLE || event.getButton() != MouseButton.PRIMARY || !enabled.get() || busy.getAsBoolean())
            return;
        for(Node node = event.getTarget() instanceof Node target ? target : null; node != null && node != list;
            node = node.getParent())
        {
            if(node instanceof ListCell<?> cell)
            {
                if(!cell.isEmpty() && cell.getItem() instanceof Game game)
                {
                    armedGame = game;
                    armedCell = cell;
                    pressX = event.getSceneX();
                    pressY = event.getSceneY();
                    state = State.ARMED;
                }
                return;
            }
        }
    }

    private void armedDrag(MouseEvent event)
    {
        if(state != State.ARMED) return;
        if(Math.hypot(event.getSceneX() - pressX, event.getSceneY() - pressY) < DRAG_THRESHOLD) return;
        Game game = armedGame;
        ListCell<?> cell = armedCell;
        disarm();
        event.consume();
        if(enabled.get() && !busy.getAsBoolean()) pickUp(game, cell, event);
    }

    private void pickUp(Game game, ListCell<?> cell, MouseEvent event)
    {
        Scene scene = list.getScene();
        int index = list.getItems().indexOf(game);
        if(scene == null || index < 0) return;
        int current = currentGameIndex.get() - displayedRoundStart.get();
        boolean locked = current >= 0 && current < list.getItems().size() && scoreActive.getAsBoolean();
        if(locked && index == current)
        {
            showBlocked(current);
            return;
        }
        int firstOpen = locked ? current + 1 : 0;
        for(int row = 0; row < list.getItems().size(); row++)
            if(list.getItems().get(row).getPlayed()) firstOpen = Math.max(firstOpen, row + 1);
        if(!game.canReorder() || index < firstOpen) return;

        Bounds row = cell.localToScene(cell.getLayoutBounds());
        originalOrder = new ArrayList<>(list.getItems());
        origin = index;
        slot = index;
        firstOpenSlot = firstOpen;
        scoreLockedRow = locked ? current : -1;
        warned = false;
        grabX = event.getSceneX() - row.getMinX();
        grabY = event.getSceneY() - row.getMinY();
        pointerX = event.getSceneX();
        pointerY = event.getSceneY();
        rowWidth = row.getWidth();
        floater = createFloater(game, row);
        overlay.getChildren().add(floater);
        overlay.toFront();
        list.getSelectionModel().clearSelection();
        list.pseudoClassStateChanged(REORDERING, true);
        held.set(game);

        state = State.HELD;
        dragScene = scene;
        dragWindow = scene.getWindow();
        sceneCursor = scene.getCursor();
        scene.setCursor(Cursor.CLOSED_HAND);
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, sceneDragged);
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, sceneReleased);
        scene.addEventFilter(KeyEvent.ANY, sceneKey);
        scene.addPostLayoutPulseListener(paintRows);
        if(dragWindow != null) dragWindow.focusedProperty().addListener(windowFocus);
        startedAt = System.nanoTime();
        lastFrame = startedAt;
        paintFloater(startedAt);
        animation.start();
        ButtonSounds.playSchedulePickup(list);
    }

    private StackPane createFloater(Game game, Bounds row)
    {
        StackPane card = new StackPane(renderer.build(game));
        card.getStyleClass().add("schedule-drag-row");
        card.setManaged(false);
        Color edge = accent.apply(game);
        if(edge != null)
        {
            Region stripe = new Region();
            stripe.setMinWidth(7);
            stripe.setPrefWidth(7);
            stripe.setMaxWidth(7);
            stripe.setBackground(new Background(new BackgroundFill(edge, CornerRadii.EMPTY, Insets.EMPTY)));
            StackPane.setAlignment(stripe, Pos.CENTER_LEFT);
            card.getChildren().add(stripe);
        }
        card.setEffect(liftShadow);
        card.resize(row.getWidth(), row.getHeight());
        return card;
    }

    private void sceneDragged(MouseEvent event)
    {
        pointerX = event.getSceneX();
        pointerY = event.getSceneY();
        event.consume();
    }

    private void sceneReleased(MouseEvent event)
    {
        event.consume();
        if(state != State.HELD || event.getButton() != MouseButton.PRIMARY) return;
        pointerX = event.getSceneX();
        pointerY = event.getSceneY();
        updateSlot();
        drop();
    }

    private void sceneKey(KeyEvent event)
    {
        if(state != State.HELD) return;
        event.consume();
        if(event.getEventType() == KeyEvent.KEY_PRESSED && event.getCode() == KeyCode.ESCAPE) returnToOrigin();
    }

    private void drop()
    {
        if(slot < 0) moveSlot(origin);
        else if(slot != origin)
        {
            int base = displayedRoundStart.get();
            committing = true;
            try
            {
                // The schedule takes an insertion point in the order before the game is removed.
                reorder.reorderGame(base + origin, base + (slot > origin ? slot + 1 : slot));
            }
            finally { committing = false; }
        }
        ButtonSounds.playScheduleDrop(list);
        settle();
    }

    private void returnToOrigin()
    {
        moveSlot(origin);
        settle();
    }

    private void settle()
    {
        settleFromX = floater.getLayoutX();
        settleFromY = floater.getLayoutY();
        settleFromWidth = floater.getWidth();
        settleLift = floater.getScaleX() - 1;
        startedAt = System.nanoTime();
        state = State.SETTLING;
    }

    private void frame(long now)
    {
        double elapsed = Math.max(0, (now - lastFrame) / 1_000_000.0);
        lastFrame = now;
        if(state == State.HELD)
        {
            if(!enabled.get())
            {
                interrupt();
                return;
            }
            autoScroll(elapsed);
            updateSlot();
        }
        double decay = Math.exp(-elapsed / ROW_EASE_MILLIS);
        rowOffsets.replaceAll((game, offset) -> offset * decay);
        rowOffsets.values().removeIf(offset -> Math.abs(offset) < 0.2);
        paintFloater(now);
    }

    private void paintFloater(long now)
    {
        double elapsed = (now - startedAt) / 1_000_000.0;
        double sceneX;
        double sceneY;
        double width = rowWidth;
        double lift;
        if(state == State.SETTLING)
        {
            double progress = Math.clamp(elapsed / SETTLE_MILLIS, 0, 1);
            double eased = 1 - Math.pow(1 - progress, 3);
            Point2D target = slotPosition();
            if(target != null)
            {
                Point2D local = root.sceneToLocal(target);
                floater.relocate(settleFromX + (local.getX() - settleFromX) * eased,
                    settleFromY + (local.getY() - settleFromY) * eased);
                Node viewport = list.lookup(".clipped-container");
                if(viewport != null) width = viewport.getLayoutBounds().getWidth();
                floater.resize(settleFromWidth + (width - settleFromWidth) * eased, floater.getHeight());
            }
            applyLift(settleLift * (1 - eased));
            if(progress >= 1) finish();
            return;
        }
        double progress = Math.clamp(elapsed / LIFT_MILLIS, 0, 1);
        lift = LIFT_SCALE * (1 - (1 - progress) * (1 - progress));
        sceneX = pointerX - grabX;
        sceneY = pointerY - grabY;
        Bounds area = root.localToScene(root.getLayoutBounds());
        sceneX = Math.clamp(sceneX, area.getMinX() + 4 - width, Math.max(area.getMinX(), area.getMaxX() - 4));
        sceneY = Math.clamp(sceneY, area.getMinY(), Math.max(area.getMinY(), area.getMaxY() - floater.getHeight()));
        Point2D local = root.sceneToLocal(sceneX, sceneY);
        floater.relocate(local.getX(), local.getY());
        applyLift(lift);
    }

    private void applyLift(double lift)
    {
        floater.setScaleX(1 + lift);
        floater.setScaleY(1 + lift);
        double strength = Math.clamp(lift / LIFT_SCALE, 0, 1);
        liftShadow.setRadius(20 * strength);
        liftShadow.setOffsetY(7 * strength);
    }

    private void autoScroll(double elapsedMillis)
    {
        if(slot < 0 || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return;
        Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
        double contentHeight = list.getItems().size() * list.getFixedCellSize();
        if(contentHeight <= visible.getHeight() + 0.5) return;
        double center = floaterCenterY();
        double pressure = 0;
        if(center < visible.getMinY() + SCROLL_EDGE)
            pressure = -Math.min(1, (visible.getMinY() + SCROLL_EDGE - center) / SCROLL_EDGE);
        else if(center > visible.getMaxY() - SCROLL_EDGE)
            pressure = Math.min(1, (center - visible.getMaxY() + SCROLL_EDGE) / SCROLL_EDGE);
        if(pressure != 0) flow.scrollPixels(pressure * SCROLL_SPEED * elapsedMillis / 1000);
    }

    private double floaterCenterY() { return pointerY - grabY + floater.getHeight() / 2; }

    private void updateSlot()
    {
        if(!(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return;
        Bounds bounds = list.localToScene(list.getLayoutBounds());
        double centerX = pointerX - grabX + rowWidth / 2;
        double centerY = floaterCenterY();
        // The list shrinks when the slot closes, so re-entry uses a tighter edge to avoid flicker.
        double margin = slot >= 0 ? LEAVE_MARGIN : ENTER_MARGIN;
        boolean inside = centerX >= bounds.getMinX() - margin && centerX <= bounds.getMaxX() + margin
            && centerY >= bounds.getMinY() - margin && centerY <= bounds.getMaxY() + margin;
        if(!inside)
        {
            warned = false;
            moveSlot(-1);
            return;
        }
        double rowHeight = list.getFixedCellSize();
        double viewportTop = viewport.localToScene(viewport.getLayoutBounds()).getMinY();
        int requested = (int)Math.floor((centerY - viewportTop + scrollOffset(flow)) / rowHeight);
        if(requested < firstOpenSlot && scoreLockedRow >= 0)
        {
            if(!warned) showBlocked(scoreLockedRow);
            warned = true;
        }
        else if(requested >= firstOpenSlot) warned = false;
        int others = originalOrder.size() - 1;
        moveSlot(Math.clamp(requested, firstOpenSlot, Math.max(firstOpenSlot, others)));
    }

    /** Moves the open slot and starts each displaced row from where it was last drawn. */
    private void moveSlot(int next)
    {
        if(next == slot) return;
        Game game = held.get();
        var items = list.getItems();
        Map<Game, Integer> before = new IdentityHashMap<>();
        for(int index = 0; index < items.size(); index++) before.put(items.get(index), index);
        int oldSize = items.size();
        if(slot >= 0) items.remove(slot);
        if(next >= 0) items.add(next, game);
        slot = next;
        double rowHeight = list.getFixedCellSize();
        for(int index = 0; index < items.size(); index++)
        {
            Game row = items.get(index);
            Integer previous = before.get(row);
            if(row == game || previous == null || previous == index) continue;
            rowOffsets.merge(row, (previous - index) * rowHeight, Double::sum);
        }
        if(items.size() != oldSize) slotsChanged.run();
    }

    private void paintRows()
    {
        for(Node node : list.lookupAll(".list-cell"))
        {
            if(!(node instanceof ListCell<?> cell)) continue;
            Double offset = cell.isEmpty() ? null : rowOffsets.get(cell.getItem());
            double translate = offset == null ? 0 : offset;
            if(cell.getTranslateY() != translate) cell.setTranslateY(translate);
        }
    }

    private Point2D slotPosition()
    {
        if(slot < 0 || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return null;
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return null;
        Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
        double rowHeight = list.getFixedCellSize();
        double y = visible.getMinY() + slot * rowHeight - scrollOffset(flow);
        return new Point2D(visible.getMinX(), Math.clamp(y, visible.getMinY(),
            Math.max(visible.getMinY(), visible.getMaxY() - rowHeight)));
    }

    private double scrollOffset(VirtualFlow<?> flow)
    {
        var first = flow.getFirstVisibleCell();
        return first == null ? 0 : first.getIndex() * list.getFixedCellSize() - first.getLayoutY();
    }

    private void finish()
    {
        animation.stop();
        if(dragScene != null)
        {
            dragScene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, sceneDragged);
            dragScene.removeEventFilter(MouseEvent.MOUSE_RELEASED, sceneReleased);
            dragScene.removeEventFilter(KeyEvent.ANY, sceneKey);
            dragScene.removePostLayoutPulseListener(paintRows);
            dragScene.setCursor(sceneCursor);
        }
        if(dragWindow != null) dragWindow.focusedProperty().removeListener(windowFocus);
        dragScene = null;
        dragWindow = null;
        overlay.getChildren().remove(floater);
        floater = null;
        rowOffsets.clear();
        paintRows();
        held.set(null);
        list.pseudoClassStateChanged(REORDERING, false);
        originalOrder = List.of();
        state = State.IDLE;
    }

    /** Shows a brief notice beside the locked game and gives its row a small shake. */
    private void showBlocked(int row)
    {
        if(!(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return;
        if(notice == null) notice = createNotice();
        if(noticeTimeline != null) noticeTimeline.stop();
        if(!overlay.getChildren().contains(notice)) overlay.getChildren().addFirst(notice);
        overlay.toFront();
        notice.applyCss();
        double width = notice.prefWidth(-1);
        double height = notice.prefHeight(width);
        notice.resize(width, height);
        notice.layout();

        Node cell = flow.getVisibleCell(row);
        Bounds anchor = (cell != null ? cell : list).localToScene((cell != null ? cell : list).getLayoutBounds());
        Bounds listBounds = list.localToScene(list.getLayoutBounds());
        Bounds area = root.localToScene(root.getLayoutBounds());
        boolean below = cell != null && row == 0;
        double y = below ? anchor.getMaxY() + 5 : anchor.getMinY() - height - 5;
        double x = listBounds.getMinX() + (listBounds.getWidth() - width) / 2;
        Point2D local = root.sceneToLocal(Math.clamp(x, area.getMinX() + 6, Math.max(area.getMinX() + 6, area.getMaxX() - width - 6)),
            Math.clamp(y, area.getMinY() + 6, Math.max(area.getMinY() + 6, area.getMaxY() - height - 6)));
        notice.relocate(local.getX(), local.getY());
        double rise = below ? -5 : 5;
        noticeTimeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(notice.opacityProperty(), notice.getOpacity()),
                new KeyValue(notice.translateYProperty(), rise)),
            new KeyFrame(Duration.millis(130), new KeyValue(notice.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(notice.translateYProperty(), 0, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.millis(2030), new KeyValue(notice.opacityProperty(), 1)),
            new KeyFrame(Duration.millis(2250), new KeyValue(notice.opacityProperty(), 0, Interpolator.EASE_IN)));
        noticeTimeline.setOnFinished(event -> overlay.getChildren().remove(notice));
        noticeTimeline.play();
        shakeRow(cell);
    }

    private HBox createNotice()
    {
        Region spark = new Region();
        spark.getStyleClass().add("schedule-lock-spark");
        Label message = new Label(BLOCKED_MESSAGE);
        message.getStyleClass().add("schedule-lock-text");
        HBox box = new HBox(8, spark, message);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("schedule-lock-notice");
        box.setManaged(false);
        box.setOpacity(0);
        return box;
    }

    private void shakeRow(Node row)
    {
        if(shake != null) shake.stop();
        if(shakenRow != null) shakenRow.setTranslateX(0);
        shakenRow = row;
        if(row == null) return;
        var x = row.translateXProperty();
        shake = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(x, 0)),
            new KeyFrame(Duration.millis(45), new KeyValue(x, -4)),
            new KeyFrame(Duration.millis(105), new KeyValue(x, 3.5)),
            new KeyFrame(Duration.millis(165), new KeyValue(x, -2)),
            new KeyFrame(Duration.millis(215), new KeyValue(x, 1)),
            new KeyFrame(Duration.millis(250), new KeyValue(x, 0)));
        shake.play();
    }
}
