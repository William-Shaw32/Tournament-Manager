package ui.standings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.image.Image;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Transform;
import javafx.util.Duration;
import model.Player;
import ui.style.PlayerBackgrounds;

/**
 * Plays standing changes on the player table. An award swaps the player's light for a medal light and trophy,
 * while an elimination drains the colour to reveal the grey row underneath.
 * The result is saved immediately. This only controls when each row shows it.
 */
final class StandingAward
{
    /** The time between neighbouring rows when standings change in sequence. */
    static final double SEQUENCE_STEP_MILLIS = 70;

    private final StackPane root;
    private final TableView<Player> table;
    private final TableColumn<Player, String> nameColumn;
    private final Group overlay = new Group();
    private final Set<Player> held = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Player> starting = new ArrayList<>();
    private final List<StandingRow> rows = new ArrayList<>();
    private final Map<Player, Double> delays = new IdentityHashMap<>();
    private final Map<Player, Placed> restingNames = new IdentityHashMap<>();
    private final Map<Player, Image> rowsBeforeDrain = new IdentityHashMap<>();
    private final Map<Player, Image> rowsBeforeRestore = new IdentityHashMap<>();
    private final PauseTransition wait = new PauseTransition();
    private final Runnable pulse = this::pulse;
    private Scene pulseScene;
    private long startedAt;

    StandingAward(StackPane root, TableView<Player> table, TableColumn<Player, String> nameColumn)
    {
        this.root = root;
        this.table = table;
        this.nameColumn = nameColumn;
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        root.getChildren().add(overlay);
        wait.setOnFinished(event -> start());
    }

    /** True while a saved placement is waiting for its moment to appear on the table. */
    boolean isHeld(Player player) { return held.contains(player); }

    boolean isPlaying() { return !held.isEmpty() || !starting.isEmpty() || !rows.isEmpty(); }

    /**
     * Keeps these rows looking as they did before their change
     * @param startDelays Each changed player and how long after the reveal their row begins
     */
    void hold(Map<Player, Double> startDelays)
    {
        if(startDelays.isEmpty()) return;
        held.addAll(startDelays.keySet());
        delays.putAll(startDelays);
        table.refresh();
    }

    /** How long the held changes take from the moment they are revealed. */
    double durationMillis()
    {
        double longest = 0;
        for(Player player : held)
            longest = Math.max(longest, delays.getOrDefault(player, 0.0)
                + (player.getPlacement() > 0 ? AwardRow.DURATION_MILLIS : SweptRow.DURATION_MILLIS));
        return longest;
    }

    /** Starts any held awards after a short delay. */
    void reveal(double delayMillis)
    {
        if(held.isEmpty()) return;
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing())
        {
            finish();
            return;
        }
        wait.stop();
        wait.setDuration(Duration.millis(Math.max(1, delayMillis)));
        wait.playFromStart();
    }

    /** Shows every award in its final state right away. */
    void finish()
    {
        wait.stop();
        boolean hadHeld = !held.isEmpty();
        held.clear();
        starting.clear();
        rows.clear();
        delays.clear();
        restingNames.clear();
        rowsBeforeDrain.clear();
        rowsBeforeRestore.clear();
        overlay.getChildren().clear();
        stopPulses();
        if(hadHeld) table.refresh();
    }

    /**
     * Remembers how these rows look now, grey or with a medal, before they return to their own colour.
     * Call this before the change, then {@link #playRestore()} once the table shows it.
     */
    void prepareRestore(Collection<Player> players)
    {
        rowsBeforeRestore.clear();
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return;
        for(Player player : players)
        {
            TableRow<?> row = visibleRow(player);
            if(row != null && row.getWidth() > 0) rowsBeforeRestore.put(player, capture(row, row).image());
        }
    }

    /** Sweeps each remembered row away from left to right in the player's colour, uncovering how it looks now. */
    void playRestore()
    {
        if(rowsBeforeRestore.isEmpty()) return;
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing())
        {
            rowsBeforeRestore.clear();
            return;
        }
        table.refresh();
        if(pulseScene == null)
        {
            pulseScene = scene;
            // The rows need their restored look laid out before the old look is laid over them.
            pulseScene.addPostLayoutPulseListener(pulse);
        }
        Platform.requestNextPulse();
    }

    /** Takes pictures of the rows as they are, then lets them change underneath. */
    private void start()
    {
        Scene scene = root.getScene();
        if(held.isEmpty() || scene == null || scene.getWindow() == null || !scene.getWindow().isShowing())
        {
            finish();
            return;
        }
        // Keep the full name from before the trophy takes up part of the column.
        for(Player player : held)
        {
            TableRow<?> row = visibleRow(player);
            if(row == null) continue;
            if(player.getPlacement() == 0)
            {
                rowsBeforeDrain.put(player, capture(row, row).image());
                continue;
            }
            TableCell<?, ?> cell = nameCell(row);
            Text name = cell == null ? null : nameText(cell);
            if(name != null) restingNames.put(player, capture(name, row));
        }
        starting.addAll(held);
        held.clear();
        table.refresh();
        if(pulseScene == null)
        {
            pulseScene = scene;
            // The rows need their final trophy and name layout before they can be captured.
            pulseScene.addPostLayoutPulseListener(pulse);
        }
        Platform.requestNextPulse();
    }

    private void stopPulses()
    {
        if(pulseScene == null) return;
        pulseScene.removePostLayoutPulseListener(pulse);
        pulseScene = null;
    }

    /** Runs after each layout. New animations are built once their rows have their final look, then all are painted. */
    private void pulse()
    {
        if(!rowsBeforeRestore.isEmpty())
        {
            for(Map.Entry<Player, Image> before : rowsBeforeRestore.entrySet())
            {
                TableRow<?> row = visibleRow(before.getKey());
                if(row == null || row.getWidth() <= 0) continue;
                SweptRow restore = SweptRow.restoring(before.getKey(), before.getValue(), row.getWidth(), row.getHeight());
                overlay.getChildren().add(restore.layer);
                overlay.toFront();
                paint(restore, 0);
                rows.add(restore);
            }
            rowsBeforeRestore.clear();
            startedAt = System.nanoTime();
        }
        if(!starting.isEmpty())
        {
            for(Player player : starting)
            {
                StandingRow row = player.getPlacement() > 0 ? build(player) : buildDrain(player);
                if(row != null) rows.add(row);
            }
            starting.clear();
            startedAt = System.nanoTime();
        }
        paintAt((System.nanoTime() - startedAt) / 1_000_000.0);
        if(rows.isEmpty()) stopPulses();
        else Platform.requestNextPulse();
    }

    private void paintAt(double time)
    {
        rows.removeIf(row -> {
            if(paint(row, time - delays.getOrDefault(row.player, 0.0))) return false;
            overlay.getChildren().remove(row.layer);
            return true;
        });
    }

    /** @return False once the real row is showing the finished change, or has scrolled out of sight */
    private boolean paint(StandingRow row, double time)
    {
        TableRow<?> shown = visibleRow(row.player);
        if(shown == null || time >= row.durationMillis()) return false;
        place(row.layer, row.viewportClip, shown);
        row.paint(time);
        return true;
    }

    /** Covers an eliminated player's row with its old picture, which drains away. */
    private SweptRow buildDrain(Player player)
    {
        Image before = rowsBeforeDrain.remove(player);
        TableRow<?> row = visibleRow(player);
        if(before == null || row == null || row.getWidth() <= 0) return null;
        SweptRow drain = SweptRow.draining(player, before, row.getWidth(), row.getHeight());
        overlay.getChildren().add(drain.layer);
        overlay.toFront();
        paint(drain, 0);
        return drain;
    }

    /** Lines a row's layer up with its table row and keeps it inside the scrolling area. */
    private void place(Group layer, Rectangle viewportClip, TableRow<?> row)
    {
        Bounds bounds = root.sceneToLocal(row.localToScene(row.getLayoutBounds()));
        layer.setLayoutX(bounds.getMinX());
        layer.setLayoutY(bounds.getMinY());
        if(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow && flow.lookup(".clipped-container") instanceof Node viewport)
        {
            Bounds visible = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
            viewportClip.setX(visible.getMinX() - bounds.getMinX());
            viewportClip.setY(visible.getMinY() - bounds.getMinY());
            viewportClip.setWidth(visible.getWidth());
            viewportClip.setHeight(visible.getHeight());
        }
    }

    private TableRow<?> visibleRow(Player player)
    {
        int index = table.getItems().indexOf(player);
        if(index < 0 || !(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)
            || !(flow.getVisibleCell(index) instanceof TableRow<?> row) || row.getItem() != player)
            return null;
        return row;
    }

    private TableCell<?, ?> nameCell(TableRow<?> row)
    {
        for(Node node : row.lookupAll(".table-cell"))
            if(node instanceof TableCell<?, ?> cell && cell.getTableColumn() == nameColumn) return cell;
        return null;
    }

    /** The cell's own text, as opposed to the rank printed inside its trophy. */
    private static Text nameText(TableCell<?, ?> cell)
    {
        for(Node node : cell.getChildrenUnmodifiable())
            if(node instanceof Text text) return text;
        return null;
    }

    /**
     * Takes apart a row that has just earned a trophy, so that its light, trophy, and name can move separately
     * @return The animation, or null when the row is out of sight or cannot be animated
     */
    private AwardRow build(Player player)
    {
        Placed restingName = restingNames.remove(player);
        TableRow<?> row = visibleRow(player);
        if(row == null || player.getPlacement() < 1 || row.getWidth() <= 0) return null;
        TableCell<?, ?> nameCell = nameCell(row);
        if(nameCell == null || nameCell.isEditing()) return null;
        Node trophy = nameCell.getGraphic();
        Text name = nameText(nameCell);
        if(trophy == null || name == null || !trophy.getStyleClass().contains("placement-trophy")) return null;

        // Picture the name and trophy on their own, then the rest of the row with both of them hidden.
        Placed nameImage = capture(name, row);
        Placed trophyImage = capture(trophy, row);
        Background medal = row.getBackground();
        double nameOpacity = name.getOpacity();
        double trophyOpacity = trophy.getOpacity();
        row.setBackground(Background.EMPTY);
        name.setOpacity(0);
        trophy.setOpacity(0);
        Placed foreground = capture(row, row);
        row.setBackground(medal);
        name.setOpacity(nameOpacity);
        trophy.setOpacity(trophyOpacity);

        double width = row.getWidth();
        double height = row.getHeight();
        Image oldLight = render(PlayerBackgrounds.standingsBackground(player.getColour()), width, height);
        Image newLight = render(medal, width, height);
        if(restingName == null)
        {
            // The centred name has moved over by half of the space the trophy now takes.
            double push = (trophy.getLayoutBounds().getWidth() + nameCell.getGraphicTextGap()) / 2;
            Bounds place = nameImage.bounds();
            restingName = new Placed(nameImage.image(),
                new BoundingBox(place.getMinX() - push, place.getMinY(), place.getWidth(), place.getHeight()));
        }
        double cellRight = nameCell.getBoundsInParent().getMaxX() - nameCell.getInsets().getRight();
        AwardRow award = new AwardRow(player, oldLight, newLight, foreground, trophyImage, nameImage, restingName, cellRight);
        overlay.getChildren().add(award.layer);
        overlay.toFront();
        paint(award, 0);
        return award;
    }

    private double outputScale() { return root.getScene().getWindow().getOutputScaleX(); }

    /** Takes a picture of a row or part of one, at the screen's own resolution. */
    private Placed capture(Node node, TableRow<?> row)
    {
        double scale = outputScale();
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        Image image = node.snapshot(parameters, null);
        Bounds bounds = node == row ? new BoundingBox(0, 0, image.getWidth() / scale, image.getHeight() / scale)
            : row.sceneToLocal(node.getParent().localToScene(node.getBoundsInParent()));
        return new Placed(image, bounds);
    }

    /** Takes a picture of a row background on its own. */
    private Image render(Background background, double width, double height)
    {
        double scale = outputScale();
        Region surface = new Region();
        surface.setBackground(background);
        surface.resize(width, height);
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        parameters.setViewport(new Rectangle2D(0, 0, Math.ceil(width * scale), Math.ceil(height * scale)));
        return surface.snapshot(parameters, null);
    }

    /** A picture of part of a row, and where it sits in that row. */
    record Placed(Image image, Bounds bounds) {}
}
