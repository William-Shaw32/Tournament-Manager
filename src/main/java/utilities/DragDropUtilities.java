package utilities;

import javafx.scene.control.ListCell;
import javafx.scene.control.ContentDisplay;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.control.ListView;
import javafx.css.PseudoClass;
import javafx.scene.Node;

import data_classes.Game;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import javafx.scene.paint.Color;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.util.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * This class builds the schedule rows and connects them to pick-up reordering
 * @author William Shaw
 */
public class DragDropUtilities
{
    private static final PseudoClass PLACEMENT_GAME = PseudoClass.getPseudoClass("placement-game");
    private static final PseudoClass DISCOUNTED_GAME = PseudoClass.getPseudoClass("discounted-game");
    private static final double PLAYED_OPACITY = 0.40;
    private static final double STRIKE_THICKNESS = 4;
    /** How far the line reaches past the lettering at each end. */
    private static final double STRIKE_OVERHANG = 6;
    /** Matches the crossfade on text, so a finished game settles as its numbers do. */
    private static final Duration DIM = Duration.millis(360);

    /**
     * Functional interface for building a draggable cell node used to reorder
     */
    @FunctionalInterface
    public interface CellRenderer<T>
    {
        /**
         * Builds a UI node representing the given item for use in drag-and-drop reordering.
         * @param item The item to render
         * @return A node representing the item
         */
        Node build(T item);
    }

    /**
     * Functional interface for reordering a game in the schedule list-view
     */
    @FunctionalInterface
    public interface ReorderGameHandler
    {
        /**
         * Reorders a game in the schedule list-view
         * @param oldIndex The old index of the game to be reordered
         * @param newIndex The new index of the game to be reordered
         */
        void reorderGame(int oldIndex, int newIndex);
    }

    /**
     * This function configures the schedule rows and their pick-up reordering
     * @param listView              The list-view being set up for reordering
     * @param root                  The root pane that hosts the lifted row and notices
     * @param renderer              The functional interface for building a row's matchup
     * @param accentProvider        The edge marker for each game, or null for ordinary games
     * @param reorderGameHandler    Functional interface for reordering a game in the schedule list-view
     * @param dragDropEnabled       Atomic boolean used to store whether reordering is currently enabled
     * @param busy                  True while another schedule animation owns the list
     * @param scoreActive           True while the current game has a score entered
     * @param currentGameIndex      The index of the current game (atomic)
     * @param displayedRoundStart   The first game index of the displayed round (atomic)
     * @param slotsChanged          Called when the number of slots in the list changes
     * @return The drag controller for the schedule
     */
    public static ScheduleDrag configureDragDrop(
        ListView<Game> listView,
        StackPane root,
        CellRenderer<Game> renderer,
        Function<Game, Color> accentProvider,
        ReorderGameHandler reorderGameHandler,
        AtomicBoolean dragDropEnabled,
        BooleanSupplier busy,
        BooleanSupplier scoreActive,
        AtomicInteger currentGameIndex,
        AtomicInteger displayedRoundStart,
        Runnable slotsChanged
    )
    {
        ScheduleDrag drag = new ScheduleDrag(listView, root, renderer, accentProvider, reorderGameHandler,
            dragDropEnabled, busy, scoreActive, currentGameIndex, displayedRoundStart, slotsChanged);

        // The look each game was last shown with. Rows are reused for other games, so this follows the game.
        Map<Game, Boolean> shownPlayed = new IdentityHashMap<>();
        // When each game began fading to its new look, while that fade is still running.
        Map<Game, Long> fadeStarts = new IdentityHashMap<>();
        // Sets the cell factory on the list view
        listView.setCellFactory(lv ->
        {
            // Instantiates a template cell for the list-view
            ListCell<Game> cell = new ListCell<>()
            {
                private final Region placementStripe = new Region();
                /** The matchup and its marker, dimmed once the game is played. */
                private final StackPane content = new StackPane();
                /** A single line through the whole matchup, kept bright above the dimmed lettering. */
                private final Region strike = new Region();
                private final StackPane rowGraphic = new StackPane(content, strike)
                {
                    @Override
                    protected void layoutChildren()
                    {
                        super.layoutChildren();
                        placeStrike();
                    }
                };
                private Game builtFor;
                private String builtMatchup;
                private FadeTransition dimming;
                private Game dimmingFor;

                {
                    // Keeps the marker independent of selection, focus, and drag background styling
                    rowGraphic.setMouseTransparent(true);
                    rowGraphic.setMinWidth(0);
                    rowGraphic.setPrefWidth(0);
                    content.getStyleClass().add("schedule-row-content");
                    content.setMinWidth(0);
                    strike.getStyleClass().add("discount-strike");
                    strike.setManaged(false);
                    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                    placementStripe.getStyleClass().add("placement-stripe");
                    placementStripe.setMinWidth(7);
                    placementStripe.setPrefWidth(7);
                    placementStripe.setMaxWidth(7);
                    StackPane.setAlignment(placementStripe, Pos.CENTER_LEFT);
                    drag.heldGameProperty().addListener((property, oldGame, newGame) -> showRow());
                }

                @Override
                protected void layoutChildren()
                {
                    super.layoutChildren();
                    if(getGraphic() != rowGraphic) return;
                    // Fit the graphic to the visible row without feeding its width back into the scroll area.
                    Insets insets = getInsets();
                    rowGraphic.resizeRelocate(insets.getLeft(), insets.getTop(),
                        Math.max(0, getWidth() - insets.getLeft() - insets.getRight()),
                        Math.max(0, getHeight() - insets.getTop() - insets.getBottom()));
                }

                /** Leaves the held game's row empty so it reads as an open slot. */
                private void showRow()
                {
                    Game item = getItem();
                    if(isEmpty() || item == null) return;
                    boolean open = item == drag.heldGameProperty().get();
                    setGraphic(open ? null : rowGraphic);
                    setText(open ? null : item.toString());
                }

                /**
                 * Updates the visual representation of this cell
                 * @param item The item associated with the cell
                 * @param empty True if the cell is empty, false otherwise
                 */
                @Override
                protected void updateItem(Game item, boolean empty)
                {
                    super.updateItem(item, empty);
                    // A game the sweep has yet to reach waits for its line to be drawn.
                    pseudoClassStateChanged(DISCOUNTED_GAME, !empty && item != null && item.isDiscounted()
                        && !DiscountSweep.holds(listView, item));
                    // Resets recycled markers while leaving normal selection styling to CSS
                    Color accent = empty || item == null ? null : accentProvider.apply(item);
                    pseudoClassStateChanged(PLACEMENT_GAME, accent != null);
                    if (empty || item == null)
                    {
                        setText(null);
                        setGraphic(null);
                        setOpacity(1.0);
                        dim(null, false);
                    }
                    else
                    {
                        placementStripe.setVisible(accent != null);
                        if(accent != null)
                            placementStripe.setBackground(new Background(new BackgroundFill(accent, CornerRadii.EMPTY, Insets.EMPTY)));
                        // Keep the same labels while the matchup reads the same, so text changes can fade on them.
                        if(item != builtFor || !item.toString().equals(builtMatchup))
                        {
                            content.getChildren().setAll(renderer.build(item), placementStripe);
                            builtFor = item;
                            builtMatchup = item.toString();
                        }
                        showRow();
                        dim(item, item.getPlayed());
                    }
                }

                /**
                 * Dims played games. A game that has just been played, or put back, fades from its old look
                 * to its new one, while a game that was already shown that way appears as it is. The list
                 * may move a game to another row partway through, so that row picks up the same fade.
                 */
                private void dim(Game game, boolean played)
                {
                    // The list's hidden measuring and spare rows must not use up a game's change.
                    boolean onScreen = isVisible() && getParent() != null && getParent().isVisible() && getScene() != null;
                    Boolean before = game == null || !onScreen ? null : shownPlayed.put(game, played);
                    if(before != null && before != played) fadeStarts.put(game, System.nanoTime());
                    double target = played ? PLAYED_OPACITY : 1.0;
                    Long started = game == null ? null : fadeStarts.get(game);
                    double elapsed = started == null ? DIM.toMillis() : (System.nanoTime() - started) / 1e6;
                    if(elapsed >= DIM.toMillis())
                    {
                        if(game != null) fadeStarts.remove(game);
                        stopDimming();
                        content.setOpacity(target);
                        return;
                    }
                    // Redrawing the same game while it fades lets the fade carry on.
                    if(dimming != null && dimmingFor == game && dimming.getToValue() == target) return;
                    stopDimming();
                    dimming = new FadeTransition(DIM, content);
                    dimming.setFromValue(played ? 1.0 : PLAYED_OPACITY);
                    dimming.setToValue(target);
                    dimming.setInterpolator(Interpolator.EASE_BOTH);
                    dimming.setOnFinished(event -> {
                        dimming = null;
                        dimmingFor = null;
                    });
                    dimmingFor = game;
                    dimming.playFrom(Duration.millis(elapsed));
                }

                /** Runs the line from the start of the first name to the end of the second, through their middle. */
                private void placeStrike()
                {
                    double left = Double.MAX_VALUE;
                    double right = -Double.MAX_VALUE;
                    double middle = rowGraphic.getHeight() / 2;
                    // The names settle their own positions within the row first.
                    content.layout();
                    for(Node node : content.lookupAll(".text"))
                    {
                        if(!node.isVisible()) continue;
                        javafx.geometry.Bounds shown = rowGraphic.sceneToLocal(node.localToScene(node.getLayoutBounds()));
                        if(shown == null || shown.getWidth() <= 0) continue;
                        if(shown.getMinX() < left) middle = shown.getCenterY();
                        left = Math.min(left, shown.getMinX());
                        right = Math.max(right, shown.getMaxX());
                    }
                    if(left > right)
                    {
                        strike.resizeRelocate(0, 0, 0, 0);
                        return;
                    }
                    double thickness = STRIKE_THICKNESS;
                    strike.resizeRelocate(left - STRIKE_OVERHANG, middle - thickness / 2,
                        right - left + STRIKE_OVERHANG * 2, thickness);
                }

                private void stopDimming()
                {
                    if(dimming != null) dimming.stop();
                    dimming = null;
                    dimmingFor = null;
                }
            };
            return cell;
        });
        return drag;
    }
}
