package ui.standings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.image.Image;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import model.Player;
import ui.style.LightRibbons;

/** Draws short roster changes over the table without animating its layout or recycled cells. */
final class PlayerRowAnimation
{
    private static final double DURATION_NANOS = 185_000_000.0;
    private static final double RETREAT_NANOS = 150_000_000.0;
    private static final double COLLAPSE_NANOS = 90_000_000.0;
    /** How long a removed player's row takes to go out, which the rows around it wait for. */
    static final double DEPARTURE_MILLIS = (RETREAT_NANOS + COLLAPSE_NANOS) / 1_000_000;
    private static final Color VEIL = Color.web("#111a2b", 0.91);
    private static final Color TABLE_SURFACE = Color.web("#101a2d");

    private final StackPane root;
    private final TableView<Player> table;
    private final Group overlay = new Group();
    private final List<Swirl> swirls = new ArrayList<>();
    private final Runnable pulse = this::paint;
    private Scene pulseScene;

    PlayerRowAnimation(StackPane root, TableView<Player> table)
    {
        this.root = root;
        this.table = table;
        overlay.setManaged(false);
        overlay.setPickOnBounds(false);
        root.getChildren().add(overlay);
        root.sceneProperty().addListener((property, oldScene, newScene) -> clear());
        table.addEventFilter(KeyEvent.KEY_PRESSED, event -> discard(Swirl::isDeparture));
    }

    void added(Player player)
    {
        discard(Swirl::isDeparture);
        enqueue(new Swirl(player, null));
    }

    /** Hold the old layout long enough to let the departing row's light go out first. */
    void removing(Player player)
    {
        discard(s -> s.isDeparture() || s.player == player);
        var frame = visibleRow(player);
        if(frame == null) return;
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        Bounds tableBounds = root.sceneToLocal(table.localToScene(table.getLayoutBounds()));
        if(tableBounds == null || tableBounds.getWidth() <= 0 || tableBounds.getHeight() <= 0) return;
        var departure = new Departure(frame, tableBounds, table.snapshot(parameters, null));
        enqueue(new Swirl(player, departure));
    }

    private void discard(Predicate<Swirl> stale)
    {
        swirls.removeIf(s -> {
            if(!stale.test(s)) return false;
            overlay.getChildren().remove(s.canvas);
            return true;
        });
        if(swirls.isEmpty()) stopPulses();
    }

    /** Whether a row is still lighting up or going out. */
    boolean isPlaying()
    {
        return pulseScene != null;
    }

    void clear()
    {
        swirls.clear();
        overlay.getChildren().clear();
        stopPulses();
    }

    /** Adds an animation, which starts with the next layout. */
    private void enqueue(Swirl swirl)
    {
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return;
        swirls.add(swirl);
        if(pulseScene == null)
        {
            pulseScene = scene;
            // Let VirtualFlow assign rows and size the table before placing the overlay.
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

    /** Paints every animation after layout, dropping those that are done or have scrolled out of sight. */
    private void paint()
    {
        long now = System.nanoTime();
        double tableHeight = table.getHeight();
        for(Iterator<Swirl> iterator = swirls.iterator(); iterator.hasNext();)
        {
            Swirl swirl = iterator.next();
            var frame = swirl.isDeparture() ? swirl.departure.row() : visibleRow(swirl.player);
            if(frame == null || !swirl.paint(frame, now, tableHeight))
            {
                overlay.getChildren().remove(swirl.canvas);
                iterator.remove();
            }
            else if(swirl.canvas.getParent() == null)
                overlay.getChildren().add(swirl.canvas);
        }
        if(swirls.isEmpty()) stopPulses();
        else Platform.requestNextPulse();
    }

    /** Where a player's row is on screen, or null when it is scrolled out of sight. */
    private RowFrame visibleRow(Player player)
    {
        int index = table.getItems().indexOf(player);
        if(index < 0 || !(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)
            || !(flow.getVisibleCell(index) instanceof TableRow<?> row) || row.getItem() != player)
            return null;
        Node viewport = flow.lookup(".clipped-container");
        if(viewport == null) return null;
        Bounds rowBounds = root.sceneToLocal(row.localToScene(row.getLayoutBounds()));
        Bounds viewportBounds = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
        if(rowBounds == null || viewportBounds == null || !rowBounds.intersects(viewportBounds)
            || rowBounds.getWidth() <= 0 || rowBounds.getHeight() <= 0)
            return null;
        return new RowFrame(rowBounds, viewportBounds);
    }

    /** A row's place on screen, and the part of the table that it can be seen in. */
    private record RowFrame(Bounds bounds, Bounds viewport) {}

    /** The table as it looked before a row was removed. It is drawn in slices so that the gap can close up. */
    private record Departure(RowFrame row, Bounds table, Image snapshot)
    {
        /** Draws a band of the old table, moved or squeezed to a new place. */
        void drawSlice(GraphicsContext art, double sourceTop, double sourceHeight, double y, double height)
        {
            if(sourceHeight <= 0 || height <= 0) return;
            double scale = snapshot.getHeight() / table.getHeight();
            art.drawImage(snapshot, 0, sourceTop * scale, snapshot.getWidth(), sourceHeight * scale,
                0, y, table.getWidth(), height);
        }
    }

    /** Light crossing one row, either as it arrives or as it leaves. */
    private static final class Swirl
    {
        private final Player player;
        private final Departure departure;
        private final Canvas canvas = new Canvas();
        private final Color glow;
        private final Color highlight;
        private long started;

        Swirl(Player player, Departure departure)
        {
            this.player = player;
            this.departure = departure;
            // During removal the snapshot covers live rows that already have new positions.
            canvas.setMouseTransparent(departure == null);
            glow = player.getColour().interpolate(Color.WHITE, 0.22);
            highlight = glow.interpolate(Color.WHITE, 0.65);
        }

        boolean isDeparture() { return departure != null; }

        /**
         * Draws a frame. An arriving row is uncovered from left to right behind the ribbons
         * @return False once the animation is over
         */
        boolean paint(RowFrame frame, long now, double tableHeight)
        {
            if(started == 0) started = now;
            double elapsed = now - started;
            if(isDeparture()) return paintDeparture(frame, elapsed, tableHeight);
            double progress = elapsed / DURATION_NANOS;
            if(progress >= 1) return false;
            Bounds row = frame.bounds();
            Bounds viewport = frame.viewport();
            double width = row.getWidth();
            double height = row.getHeight();
            canvas.relocate(row.getMinX(), row.getMinY());
            if(canvas.getWidth() != width) canvas.setWidth(width);
            if(canvas.getHeight() != height) canvas.setHeight(height);

            GraphicsContext art = canvas.getGraphicsContext2D();
            art.clearRect(0, 0, width, height);
            art.save();
            art.beginPath();
            art.rect(viewport.getMinX() - row.getMinX(), viewport.getMinY() - row.getMinY(),
                viewport.getWidth(), viewport.getHeight());
            art.clip();

            double revealed = ease(progress);
            double head = -18 + (width + 36) * revealed;
            drawVeil(art, width, height, head);
            drawRibbons(art, width, height, head, revealed);
            art.restore();
            return true;
        }

        /** Covers the part of the row that the light has not reached yet. */
        private void drawVeil(GraphicsContext art, double width, double height, double head)
        {
            art.setFill(new LinearGradient(head - 14, 0, head + 30, 0, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.TRANSPARENT), new Stop(1, VEIL)));
            art.fillRect(0, 0, width, height);
        }

        /**
         * Draws a frame of a row leaving. Its light retreats to the left, and then the gap it leaves closes up
         * @return False once the animation is over
         */
        private boolean paintDeparture(RowFrame frame, double elapsed, double liveTableHeight)
        {
            if(elapsed >= RETREAT_NANOS + COLLAPSE_NANOS) return false;

            Bounds table = departure.table();
            Bounds row = frame.bounds();
            Bounds viewport = frame.viewport();
            double top = Math.max(row.getMinY(), viewport.getMinY()) - table.getMinY();
            double bottom = Math.min(row.getMaxY(), viewport.getMaxY()) - table.getMinY();
            double gap = bottom - top;
            if(gap <= 0) return false;
            double collapse = Math.max(0, (elapsed - RETREAT_NANOS) / COLLAPSE_NANOS);
            double gapLeft = gap * (1 - ease(collapse));
            double insetX = viewport.getMinX() - table.getMinX();

            if(canvas.getWidth() != table.getWidth()) canvas.setWidth(table.getWidth());
            if(canvas.getHeight() != table.getHeight()) canvas.setHeight(table.getHeight());
            canvas.relocate(table.getMinX(), table.getMinY());
            GraphicsContext art = canvas.getGraphicsContext2D();
            art.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
            art.save();
            // A scrolling table can keep its height after removal. Slide its body, leaving the frame in place.
            double tailEnd = table.getHeight();
            if(collapse > 0 && table.getHeight() - liveTableHeight < gap - 0.5)
            {
                art.beginPath();
                art.rect(insetX, viewport.getMinY() - table.getMinY(), viewport.getWidth(), viewport.getHeight());
                art.clip();
                tailEnd = viewport.getMaxY() - table.getMinY();
            }
            // The rows above stay where they are, while those below move up as the gap closes.
            departure.drawSlice(art, 0, top, 0, top);
            departure.drawSlice(art, bottom, tailEnd - bottom, top + gapLeft, tailEnd - bottom);
            departure.drawSlice(art, top, gap, top, gapLeft);
            art.setFill(TABLE_SURFACE);
            art.fillRect(insetX, top, viewport.getWidth(), gapLeft);

            if(elapsed < RETREAT_NANOS)
            {
                double progress = elapsed / RETREAT_NANOS;
                double revealed = 1 - ease(progress);
                double width = row.getWidth();
                double head = -18 + (width + 36) * revealed;
                double rowX = row.getMinX() - table.getMinX();
                art.save();
                art.beginPath();
                art.rect(insetX, top, viewport.getWidth(), gap);
                art.clip();
                if(head > 0)
                {
                    art.save();
                    art.beginPath();
                    art.rect(rowX, top, Math.min(head, width), gap);
                    art.clip();
                    art.setGlobalAlpha(1 - 0.50 * progress);
                    departure.drawSlice(art, top, gap, top, gap);
                    art.restore();
                }
                art.translate(rowX, row.getMinY() - table.getMinY());
                drawRibbons(art, width, row.getHeight(), head, revealed);
                art.restore();
            }
            art.restore();
            return true;
        }

        private static double ease(double progress) { return progress * progress * (3 - 2 * progress); }

        private void drawRibbons(GraphicsContext art, double width, double height, double head, double revealed)
        {
            LightRibbons.draw(art, width, height, head, revealed, glow, highlight, 1);
        }
    }
}
