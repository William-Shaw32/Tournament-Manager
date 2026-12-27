package ui.bracket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.animation.AnimationTimer;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.Background;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import ui.style.LightRibbons;

/**
 * Loads players into the bracket as they advance, the same way a game loads onto the scoreboard: the
 * empty slot is swept away from left to right by light in the player's colour, uncovering their name.
 * Every slot that fills at once loads together.
 */
final class BracketAdvance
{
    /** Matches the scoreboard's load. */
    private static final double LOAD_MILLIS = 260;
    private static final double SWEEP_FEATHER = 30;
    private static final double RIBBON_ROW_HEIGHT = 46;

    private final Pane bracket;
    private final Predicate<Label> empty;
    private final Background emptyBackground;
    private final Group overlay = new Group();
    /** The slots that were empty when the bracket was last drawn, by where they sit. */
    private Map<String, EmptySlot> emptySlots = new HashMap<>();
    private final List<Slot> loading = new ArrayList<>();
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now) { paint(now); }
    };
    private long startedAt;

    /** How an empty slot looked: enough to draw it again without measuring the old one. */
    private record EmptySlot(String text, List<String> styleClasses, String style) {}

    /** One slot being loaded: a copy of the empty slot being swept away, and the light at its edge. */
    private record Slot(String key, Label emptyCopy, Rectangle mask, Canvas light, Color colour) {}

    /**
     * @param bracket The diagram the slots are drawn in
     * @param empty Whether a slot is still waiting for a player
     * @param emptyBackground How an empty slot is filled
     */
    BracketAdvance(Pane bracket, Predicate<Label> empty, Background emptyBackground)
    {
        this.bracket = bracket;
        this.empty = empty;
        this.emptyBackground = emptyBackground;
        overlay.setManaged(false);
        overlay.setMouseTransparent(true);
        overlay.setAutoSizeChildren(false);
    }

    /** Whether slots are still loading. */
    boolean isPlaying()
    {
        return !loading.isEmpty();
    }

    /**
     * Call after every redraw. Loads each slot that was empty last time and now holds a player, while
     * the window is showing, then remembers which slots are empty now.
     * @param colourOf The colour of the player now in a slot
     * @param animate False to show changes as they are, such as when the bracket has changed shape
     */
    void redrawn(Function<Label, Color> colourOf, boolean animate)
    {
        boolean showing = bracket.getScene() != null && bracket.getScene().getWindow() != null
            && bracket.getScene().getWindow().isShowing();
        Map<String, EmptySlot> nowEmpty = new LinkedHashMap<>();
        forEachSlot((key, label) -> {
            if(empty.test(label))
            {
                nowEmpty.put(key, new EmptySlot(label.getText(), List.copyOf(label.getStyleClass()), label.getStyle()));
                return;
            }
            EmptySlot before = emptySlots.get(key);
            if(!animate || !showing || before == null || loading.stream().anyMatch(slot -> slot.key().equals(key))) return;
            Color colour = colourOf.apply(label);
            if(colour != null) loading.add(slot(key, before, colour));
        });
        emptySlots = nowEmpty;
        if(loading.isEmpty()) return;
        // The overlay sits above the newly drawn cards for as long as anything is loading.
        if(!bracket.getChildren().contains(overlay)) bracket.getChildren().add(overlay);
        else overlay.toFront();
        if(startedAt == 0) animation.start();
    }

    /** Shows every slot as it now is, with nothing still loading. */
    void finish()
    {
        animation.stop();
        startedAt = 0;
        loading.clear();
        overlay.getChildren().clear();
        bracket.getChildren().remove(overlay);
    }

    /** Forgets which slots were empty, so nothing loads until the bracket has been drawn again. */
    void forget()
    {
        emptySlots = new HashMap<>();
    }

    /** Covers a slot with a copy of how it looked empty, for the arriving player's light to sweep away. */
    private Slot slot(String key, EmptySlot before, Color colour)
    {
        Label copy = new Label(before.text());
        copy.getStyleClass().setAll(before.styleClasses());
        copy.setStyle(before.style());
        copy.setBackground(emptyBackground);
        copy.setManaged(false);
        Rectangle mask = new Rectangle();
        copy.setClip(mask);
        Canvas light = new Canvas();
        overlay.getChildren().addAll(copy, light);
        return new Slot(key, copy, mask, light, colour);
    }

    private void paint(long now)
    {
        if(startedAt == 0) startedAt = now;
        double progress = Math.min(1, (now - startedAt) / 1_000_000.0 / LOAD_MILLIS);
        Map<String, Label> live = new HashMap<>();
        forEachSlot(live::put);
        for(Slot slot : loading) paint(slot, live.get(slot.key()), progress);
        if(progress >= 1) finish();
    }

    /** Sweeps the empty slot away behind a moving edge of light in the player's colour. */
    private void paint(Slot slot, Label target, double progress)
    {
        Bounds bounds = target == null ? null : bracket.sceneToLocal(target.localToScene(target.getLayoutBounds()));
        boolean placed = bounds != null && bounds.getWidth() > 0 && bounds.getHeight() > 0;
        slot.emptyCopy().setVisible(placed);
        slot.light().setVisible(placed);
        if(!placed) return;
        double width = bounds.getWidth();
        double height = bounds.getHeight();
        slot.emptyCopy().resizeRelocate(bounds.getMinX(), bounds.getMinY(), width, height);
        slot.light().relocate(bounds.getMinX(), bounds.getMinY());
        if(slot.light().getWidth() != width) slot.light().setWidth(width);
        if(slot.light().getHeight() != height) slot.light().setHeight(height);

        double revealed = progress * progress * (3 - 2 * progress);
        double head = -18 + (width + 36) * revealed;
        double edge = head - SWEEP_FEATHER;
        slot.mask().setWidth(width);
        slot.mask().setHeight(height);
        slot.mask().setFill(new LinearGradient(edge - SWEEP_FEATHER / 2, 0, edge + SWEEP_FEATHER / 2, 0, false,
            CycleMethod.NO_CYCLE, new Stop(0, Color.TRANSPARENT), new Stop(1, Color.WHITE)));
        GraphicsContext art = slot.light().getGraphicsContext2D();
        art.clearRect(0, 0, width, height);
        if(progress <= 0 || progress >= 1) return;
        Color glow = slot.colour().interpolate(Color.WHITE, 0.22);
        art.save();
        art.beginPath();
        art.rect(0, 0, width, height);
        art.clip();
        LightRibbons.draw(art, width, height, head, revealed, glow, glow.interpolate(Color.WHITE, 0.65),
            Math.clamp(height / RIBBON_ROW_HEIGHT, 0.6, 1));
        art.restore();
    }

    /** Visits every player slot, keyed by where its match sits so it can be found again after a redraw. */
    private void forEachSlot(BiConsumer<String, Label> visit)
    {
        for(Node node : new ArrayList<>(bracket.getChildren()))
        {
            if(!(node instanceof VBox card) || !card.getStyleClass().contains("bracket-match")) continue;
            for(int index = 0; index < card.getChildren().size(); index++)
                if(card.getChildren().get(index) instanceof Label label)
                    visit.accept(Math.round(card.getLayoutX()) + "," + Math.round(card.getLayoutY()) + "," + index, label);
        }
    }
}
