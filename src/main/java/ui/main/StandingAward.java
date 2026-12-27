package ui.main;

import ui.style.LightRibbons;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import model.Player;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Transform;
import javafx.util.Duration;
import ui.style.DynamicColouringUtilities;

/**
 * Plays standing changes on the player table. An award swaps the player's light for a medal light and trophy,
 * while an elimination drains the colour to reveal the grey row underneath.
 * The result is saved immediately. This only controls when each row shows it.
 */
final class StandingAward
{
    private static final double UNLOAD_MILLIS = 200;
    private static final double BETWEEN_MILLIS = 30;
    private static final double LOAD_MILLIS = 320;
    private static final double DRAIN_MILLIS = 320;
    private static final double AWARD_MILLIS = UNLOAD_MILLIS + BETWEEN_MILLIS + LOAD_MILLIS;
    /** The time between neighbouring rows when standings change in sequence. */
    static final double SEQUENCE_STEP_MILLIS = 70;
    private static final double SWEEP_FEATHER = 54;
    private static final double RIBBON_SCALE = 1.1;
    private static final Color TABLE_SURFACE = Color.web("#101a2d");
    private static final Color[] MEDAL_LIGHT = {null, Color.web("#ffe173"), Color.web("#bceeff"), Color.web("#ffb785")};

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
                + (player.getPlacement() > 0 ? AWARD_MILLIS : DRAIN_MILLIS));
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

    private void pulse()
    {
        if(!rowsBeforeRestore.isEmpty())
        {
            for(Map.Entry<Player, Image> before : rowsBeforeRestore.entrySet())
            {
                TableRow<?> row = visibleRow(before.getKey());
                if(row == null || row.getWidth() <= 0) continue;
                RestoreRow restore = new RestoreRow(before.getKey(), before.getValue(), row.getWidth(), row.getHeight());
                overlay.getChildren().add(restore.layer);
                overlay.toFront();
                restore.paint(0);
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
            if(row.paint(time - delays.getOrDefault(row.player(), 0.0))) return false;
            overlay.getChildren().remove(row.layer());
            return true;
        });
    }

    private DrainRow buildDrain(Player player)
    {
        Image before = rowsBeforeDrain.remove(player);
        TableRow<?> row = visibleRow(player);
        if(before == null || row == null || row.getWidth() <= 0) return null;
        DrainRow drain = new DrainRow(player, before, row.getWidth(), row.getHeight());
        overlay.getChildren().add(drain.layer);
        overlay.toFront();
        drain.paint(0);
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

    /** Softly hides everything to the right of the moving edge of the light. */
    private static void mask(ImageView view, Rectangle clip, double edge)
    {
        clip.setFill(new LinearGradient(edge - SWEEP_FEATHER / 2, 0, edge + SWEEP_FEATHER / 2, 0, false,
            CycleMethod.NO_CYCLE, new Stop(0, Color.WHITE), new Stop(1, Color.TRANSPARENT)));
        if(view.getClip() != clip) view.setClip(clip);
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
        Image oldLight = render(DynamicColouringUtilities.standingsBackground(player.getColour()), width, height);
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
        award.paint(0);
        return award;
    }

    private double outputScale() { return root.getScene().getWindow().getOutputScaleX(); }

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

    private static double ease(double progress) { return progress * progress * (3 - 2 * progress); }

    private static ImageView view(Image image, double width, double height)
    {
        ImageView view = new ImageView(image);
        view.setFitWidth(width);
        view.setFitHeight(height);
        return view;
    }

    private record Placed(Image image, Bounds bounds) {}

    private interface StandingRow
    {
        Group layer();
        Player player();
        /** @return False once the real row is showing the finished change */
        boolean paint(double time);
    }

    /** The row as it looked before elimination, drawn over the real grey row and wiped away. */
    private final class DrainRow implements StandingRow
    {
        private final Player player;
        private final Group layer = new Group();
        private final Rectangle viewportClip = new Rectangle();
        private final ImageView before;
        private final Rectangle beforeMask = new Rectangle();
        private final Canvas ribbons;
        private final double width;
        private final double height;
        private final Color glow;

        DrainRow(Player player, Image image, double width, double height)
        {
            this.player = player;
            this.width = width;
            this.height = height;
            glow = player.getColour().interpolate(Color.WHITE, 0.22);
            before = view(image, width, height);
            beforeMask.setWidth(width);
            beforeMask.setHeight(height);
            ribbons = new Canvas(width, height);
            layer.setAutoSizeChildren(false);
            layer.setClip(viewportClip);
            layer.getChildren().addAll(before, ribbons);
        }

        @Override public Group layer() { return layer; }

        @Override public Player player() { return player; }

        @Override public boolean paint(double time)
        {
            TableRow<?> row = visibleRow(player);
            if(row == null || time >= DRAIN_MILLIS) return false;
            place(layer, viewportClip, row);
            GraphicsContext art = ribbons.getGraphicsContext2D();
            art.clearRect(0, 0, width, height);
            double progress = Math.clamp(time / DRAIN_MILLIS, 0, 1);
            double remaining = 1 - ease(progress);
            double head = -18 + (width + 36) * remaining;
            mask(before, beforeMask, head + 18);
            if(progress > 0)
            {
                art.save();
                LightRibbons.draw(art, width, height, head, remaining, glow, glow.interpolate(Color.WHITE, 0.65), RIBBON_SCALE);
                art.restore();
            }
            return true;
        }
    }

    /**
     * The row as it looked before returning to its own colour, grey or with a medal, drawn over the
     * restored row and swept away from left to right, like a game loading onto the scoreboard.
     */
    private final class RestoreRow implements StandingRow
    {
        private final Player player;
        private final Group layer = new Group();
        private final Rectangle viewportClip = new Rectangle();
        private final ImageView before;
        private final Rectangle beforeMask = new Rectangle();
        private final Canvas ribbons;
        private final double width;
        private final double height;
        private final Color glow;

        RestoreRow(Player player, Image image, double width, double height)
        {
            this.player = player;
            this.width = width;
            this.height = height;
            glow = player.getColour().interpolate(Color.WHITE, 0.22);
            before = view(image, width, height);
            beforeMask.setWidth(width);
            beforeMask.setHeight(height);
            before.setClip(beforeMask);
            ribbons = new Canvas(width, height);
            layer.setAutoSizeChildren(false);
            layer.setClip(viewportClip);
            layer.getChildren().addAll(before, ribbons);
        }

        @Override public Group layer() { return layer; }

        @Override public Player player() { return player; }

        @Override public boolean paint(double time)
        {
            TableRow<?> row = visibleRow(player);
            if(row == null || time >= LOAD_MILLIS) return false;
            place(layer, viewportClip, row);
            GraphicsContext art = ribbons.getGraphicsContext2D();
            art.clearRect(0, 0, width, height);
            double revealed = ease(Math.clamp(time / LOAD_MILLIS, 0, 1));
            double head = -18 + (width + 36) * revealed;
            // The old look stays to the right of the light and is gone behind it.
            double edge = head - 18;
            beforeMask.setFill(new LinearGradient(edge - SWEEP_FEATHER / 2, 0, edge + SWEEP_FEATHER / 2, 0, false,
                CycleMethod.NO_CYCLE, new Stop(0, Color.TRANSPARENT), new Stop(1, Color.WHITE)));
            if(revealed > 0)
            {
                art.save();
                LightRibbons.draw(art, width, height, head, revealed, glow, glow.interpolate(Color.WHITE, 0.65), RIBBON_SCALE);
                art.restore();
            }
            return true;
        }
    }

    /** One row's layers: surface, both lights, table text, trophy, name, and the leading ribbons. */
    private final class AwardRow implements StandingRow
    {
        private final Player player;
        private final Group layer = new Group();
        private final Rectangle viewportClip = new Rectangle();
        private final ImageView oldLight;
        private final ImageView newLight;
        private final ImageView trophy;
        private final ImageView name;
        private final ImageView fullName;
        private final Rectangle fullNameClip = new Rectangle();
        private final Canvas ribbons;
        private final Rectangle oldMask = new Rectangle();
        private final Rectangle newMask = new Rectangle();
        private final Placed trophyPlace;
        private final Placed namePlace;
        private final Placed restingPlace;
        private final double cellRight;
        private final double width;
        private final double height;
        private final Color oldGlow;
        private final Color newGlow;

        AwardRow(Player player, Image oldImage, Image newImage, Placed foreground, Placed trophyPlace,
            Placed namePlace, Placed restingPlace, double cellRight)
        {
            this.player = player;
            this.trophyPlace = trophyPlace;
            this.namePlace = namePlace;
            this.restingPlace = restingPlace;
            this.cellRight = cellRight;
            width = foreground.bounds().getWidth();
            height = foreground.bounds().getHeight();
            oldGlow = player.getColour().interpolate(Color.WHITE, 0.22);
            newGlow = MEDAL_LIGHT[player.getPlacement()];
            Rectangle surface = new Rectangle(width, height, TABLE_SURFACE);
            oldLight = view(oldImage, width, height);
            newLight = view(newImage, width, height);
            ImageView text = view(foreground.image(), width, height);
            trophy = view(trophyPlace.image(), trophyPlace.bounds().getWidth(), trophyPlace.bounds().getHeight());
            name = view(namePlace.image(), namePlace.bounds().getWidth(), namePlace.bounds().getHeight());
            trophy.setLayoutY(trophyPlace.bounds().getMinY());
            name.setLayoutX(namePlace.bounds().getMinX());
            name.setLayoutY(namePlace.bounds().getMinY());
            fullName = view(restingPlace.image(), restingPlace.bounds().getWidth(), restingPlace.bounds().getHeight());
            fullName.setLayoutY(restingPlace.bounds().getMinY());
            fullNameClip.setHeight(restingPlace.bounds().getHeight());
            fullName.setClip(fullNameClip);
            ribbons = new Canvas(width, height);
            oldMask.setWidth(width);
            oldMask.setHeight(height);
            newMask.setWidth(width);
            newMask.setHeight(height);
            layer.setAutoSizeChildren(false);
            layer.setClip(viewportClip);
            layer.getChildren().addAll(surface, oldLight, newLight, text, trophy, fullName, name, ribbons);
        }

        @Override public Group layer() { return layer; }

        @Override public Player player() { return player; }

        @Override public boolean paint(double time)
        {
            TableRow<?> row = visibleRow(player);
            if(row == null || time >= AWARD_MILLIS) return false;
            place(layer, viewportClip, row);
            GraphicsContext art = ribbons.getGraphicsContext2D();
            art.clearRect(0, 0, width, height);

            double unload = Math.clamp(time / UNLOAD_MILLIS, 0, 1);
            double load = Math.clamp((time - UNLOAD_MILLIS - BETWEEN_MILLIS) / LOAD_MILLIS, 0, 1);
            double revealed = ease(load);
            double head = -18 + (width + 36) * revealed;

            oldLight.setVisible(unload < 1);
            if(unload < 1)
            {
                double retreat = 1 - ease(unload);
                double oldHead = -18 + (width + 36) * retreat;
                mask(oldLight, oldMask, oldHead + 18);
                if(unload > 0) ribbon(art, oldHead, retreat, oldGlow);
            }
            newLight.setVisible(load > 0);
            if(load > 0)
            {
                mask(newLight, newMask, head + 18);
                if(load < 1) ribbon(art, head, revealed, newGlow);
            }
            placeTrophyAndName(load, head);
            return true;
        }

        /** The trophy rides in on the light, then shoves the name over when it reaches it. */
        private void placeTrophyAndName(double load, double head)
        {
            double trophyWidth = trophyPlace.bounds().getWidth();
            double finalTrophy = trophyPlace.bounds().getMinX();
            double finalName = namePlace.bounds().getMinX();
            double restingName = restingPlace.bounds().getMinX();
            double gap = finalName - (finalTrophy + trophyWidth);
            double travel = 1 - Math.pow(1 - Math.min(1, load / 0.84), 3);
            double x = -trophyWidth - 8 + (finalTrophy + trophyWidth + 8) * travel;
            x = Math.min(x, head - trophyWidth + 6);
            trophy.setVisible(load > 0);
            trophy.setLayoutX(x);
            double nameX = Math.min(Math.max(finalName, restingName), Math.max(restingName, x + trophyWidth + gap));
            fullName.setLayoutX(nameX);
            fullNameClip.setWidth(Math.max(0, cellRight - nameX));
            // A long name settles into its shortened form as it reaches its final spot.
            double settle = ease(Math.clamp((load - 0.8) / 0.2, 0, 1));
            fullName.setOpacity(1 - settle);
            name.setOpacity(settle);
            double landing = Math.clamp((load - 0.66) / 0.34, 0, 1);
            double pop = 1 + 0.14 * Math.sin(Math.PI * landing);
            trophy.setScaleX(pop);
            trophy.setScaleY(pop);
        }

        private void ribbon(GraphicsContext art, double head, double revealed, Color glow)
        {
            art.save();
            LightRibbons.draw(art, width, height, head, revealed, glow, glow.interpolate(Color.WHITE, 0.65), RIBBON_SCALE);
            art.restore();
        }
    }
}
