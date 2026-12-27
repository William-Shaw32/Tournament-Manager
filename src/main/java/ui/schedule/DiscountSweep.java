package ui.schedule;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import model.Game;

/**
 * Strikes through games that have just been discounted, drawing each row's line from left to right and
 * working down the round. Their rows show no line until the sweep reaches them. The sweep waits until
 * the rest of the screen has settled, so it plays on its own after a removal.
 */
public final class DiscountSweep
{
    private static final Object SWEEP = new Object();
    private static final PseudoClass DISCOUNTED_GAME = PseudoClass.getPseudoClass("discounted-game");
    private static final Duration STRIKE = Duration.millis(420);
    /** Each row starts partway through the one above, so the sweep flows down the round. */
    private static final Duration STAGGER = Duration.millis(190);
    private static final double SETTLE_NANOS = 160_000_000.0;
    /** Room around the line for its glow, which the reveal must not cut off. */
    private static final double GLOW = 10;

    private final ListView<Game> list;
    private final BooleanSupplier busy;
    private final Set<Game> held = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Animation> strikes = new ArrayList<>();
    private final List<Drawing> drawing = new ArrayList<>();
    private AnimationTimer waiting;

    /**
     * Prepares the sweep for a schedule list
     * @param busy True while another animation is still playing, which the sweep waits out
     */
    public DiscountSweep(ListView<Game> list, BooleanSupplier busy)
    {
        this.list = list;
        this.busy = busy;
        list.getProperties().put(SWEEP, this);
        // A different round or schedule replaces the rows, so any line still waiting shows at once.
        list.getItems().addListener((ListChangeListener<Game>)change -> {
            if(!held.isEmpty() && !list.getItems().containsAll(held)) finish();
        });
        list.itemsProperty().addListener((property, before, after) -> finish());
    }

    /** Whether this game's line is being held back until the sweep reaches it. */
    public static boolean holds(ListView<?> list, Game game)
    {
        return game != null && list.getProperties().get(SWEEP) instanceof DiscountSweep sweep && sweep.held.contains(game);
    }

    /**
     * Holds back the line on these games, then draws it across them from the top of the list once
     * everything else has finished moving. Call this before the list shows them discounted.
     */
    public void play(Collection<Game> games)
    {
        finish();
        held.addAll(games);
        if(held.isEmpty()) return;
        list.refresh();
        long[] settledSince = {0};
        waiting = new AnimationTimer()
        {
            @Override public void handle(long now)
            {
                if(busy.getAsBoolean() || list.getScene() == null)
                {
                    settledSince[0] = 0;
                    return;
                }
                if(settledSince[0] == 0) settledSince[0] = now;
                if(now - settledSince[0] < SETTLE_NANOS) return;
                stop();
                waiting = null;
                sweep();
            }
        };
        waiting.start();
    }

    /** Whether a sweep is waiting or playing. */
    public boolean isPlaying()
    {
        return !held.isEmpty() || !drawing.isEmpty();
    }

    /** Shows every waiting line right away. */
    public void finish()
    {
        if(waiting != null) waiting.stop();
        waiting = null;
        for(Animation strike : new ArrayList<>(strikes)) strike.stop();
        strikes.clear();
        for(Drawing line : new ArrayList<>(drawing)) line.end();
        if(held.isEmpty()) return;
        held.clear();
        list.refresh();
    }

    /** Strikes out the waiting games from the top down, each starting shortly after the one above it. */
    private void sweep()
    {
        List<Game> order = new ArrayList<>();
        for(Game game : list.getItems()) if(held.contains(game)) order.add(game);
        if(order.size() != held.size())
        {
            finish();
            return;
        }
        for(int i = 0; i < order.size(); i++)
        {
            Game game = order.get(i);
            if(i == 0)
            {
                strike(game);
                continue;
            }
            PauseTransition start = new PauseTransition(STAGGER.multiply(i));
            start.setOnFinished(event -> {
                strikes.remove(start);
                strike(game);
            });
            strikes.add(start);
            start.play();
        }
    }

    /** Shows one game's line and reveals it from the left. */
    private void strike(Game game)
    {
        held.remove(game);
        ListCell<?> cell = visibleCell(game);
        if(cell == null) return;
        cell.pseudoClassStateChanged(DISCOUNTED_GAME, true);
        if(!(cell.lookup(".discount-strike") instanceof Region line)) return;
        new Drawing(cell, line).play();
    }

    private ListCell<?> visibleCell(Game game)
    {
        int index = list.getItems().indexOf(game);
        if(index < 0 || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) return null;
        return flow.getVisibleCell(index) instanceof ListCell<?> cell && cell.getItem() == game ? cell : null;
    }

    /** One line being drawn. Its row may be reused for another game, which shows that game's own line. */
    private final class Drawing
    {
        private final ListCell<?> cell;
        private final Region line;
        private final Rectangle reveal = new Rectangle();
        private final DoubleProperty progress = new SimpleDoubleProperty();
        private final ChangeListener<Object> moved = (property, before, after) -> end();
        private Timeline timeline;

        Drawing(ListCell<?> cell, Region line)
        {
            this.cell = cell;
            this.line = line;
        }

        /** Uncovers the line from left to right. */
        void play()
        {
            reveal.setX(-GLOW);
            reveal.setY(-GLOW);
            reveal.heightProperty().bind(line.heightProperty().add(GLOW * 2));
            // The glow at the start stays shown, and the reveal reaches past the end so the glow there shows too.
            reveal.widthProperty().bind(line.widthProperty().add(GLOW * 2).multiply(progress));
            line.setClip(reveal);
            cell.itemProperty().addListener(moved);
            drawing.add(this);
            timeline = new Timeline(new KeyFrame(STRIKE,
                new KeyValue(progress, 1, Interpolator.SPLINE(0.45, 0, 0.25, 1))));
            timeline.setOnFinished(event -> end());
            strikes.add(timeline);
            timeline.play();
        }

        /** Shows the whole line at once, and stops watching whether its row is reused. */
        void end()
        {
            if(!drawing.remove(this)) return;
            if(timeline != null)
            {
                timeline.stop();
                strikes.remove(timeline);
            }
            cell.itemProperty().removeListener(moved);
            if(line.getClip() == reveal) line.setClip(null);
        }
    }
}
