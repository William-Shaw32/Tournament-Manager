package ui.standings;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import model.Player;

/**
 * A row's old look, drawn over its new one and swept away. An eliminated player's colour drains back to the left,
 * and a row that returns to its own colour is uncovered from left to right, like a game loading in.
 */
final class SweptRow extends StandingRow
{
    static final double DURATION_MILLIS = 320;

    private final boolean draining;
    private final ImageView before;
    private final Rectangle beforeMask;
    private final Color glow;

    private SweptRow(Player player, Image image, double width, double height, boolean draining)
    {
        super(player, width, height);
        this.draining = draining;
        glow = glowOf(player);
        before = view(image, width, height);
        beforeMask = new Rectangle(width, height);
        layer.getChildren().addAll(before, ribbons);
    }

    /** @param image The row in the player's colour, before their elimination */
    static SweptRow draining(Player player, Image image, double width, double height)
    {
        return new SweptRow(player, image, width, height, true);
    }

    /** @param image The row while it was still grey or showing a medal */
    static SweptRow restoring(Player player, Image image, double width, double height)
    {
        return new SweptRow(player, image, width, height, false);
    }

    @Override double durationMillis() { return DURATION_MILLIS; }

    @Override protected void draw(double time)
    {
        double progress = Math.clamp(time / DURATION_MILLIS, 0, 1);
        double crossed = draining ? 1 - ease(progress) : ease(progress);
        double head = headAt(crossed);
        if(draining) showBefore(before, beforeMask, head + 18);
        else showAfter(before, beforeMask, head - 18);
        if(progress > 0) ribbon(head, crossed, glow);
    }
}
