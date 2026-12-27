package ui.standings;

import javafx.scene.Group;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import model.Player;
import ui.style.LightRibbons;

/**
 * A picture of one table row changing, drawn over the real row until the change has played out. The layer
 * follows its row and stays inside the scrolling area.
 */
abstract class StandingRow
{
    private static final double SWEEP_FEATHER = 54;
    private static final double RIBBON_SCALE = 1.1;

    final Player player;
    final Group layer = new Group();
    /** Keeps the layer inside the table's scrolling area. */
    final Rectangle viewportClip = new Rectangle();
    protected final double width;
    protected final double height;
    protected final Canvas ribbons;

    StandingRow(Player player, double width, double height)
    {
        this.player = player;
        this.width = width;
        this.height = height;
        ribbons = new Canvas(width, height);
        layer.setAutoSizeChildren(false);
        layer.setClip(viewportClip);
    }

    /** How long the change takes, after which the real row shows it. */
    abstract double durationMillis();

    /** Draws everything but the row's place on screen at this moment in the change. */
    protected abstract void draw(double time);

    final void paint(double time)
    {
        ribbons.getGraphicsContext2D().clearRect(0, 0, width, height);
        draw(time);
    }

    /** Draws the ribbons of light leading a sweep. */
    protected final void ribbon(double head, double strength, Color glow)
    {
        GraphicsContext art = ribbons.getGraphicsContext2D();
        art.save();
        LightRibbons.draw(art, width, height, head, strength, glow, glow.interpolate(Color.WHITE, 0.65), RIBBON_SCALE);
        art.restore();
    }

    /** Where the front of a sweep is once it has crossed this much of the row. */
    protected final double headAt(double crossed) { return -18 + (width + 36) * crossed; }

    /** The colour of the light that sweeps a player's own colour in or out. */
    protected static Color glowOf(Player player) { return player.getColour().interpolate(Color.WHITE, 0.22); }

    /** Softly hides everything to the right of the moving edge of the light. */
    protected static void showBefore(ImageView view, Rectangle clip, double edge) { mask(view, clip, edge, Color.WHITE, Color.TRANSPARENT); }

    /** Softly hides everything to the left of the moving edge of the light. */
    protected static void showAfter(ImageView view, Rectangle clip, double edge) { mask(view, clip, edge, Color.TRANSPARENT, Color.WHITE); }

    private static void mask(ImageView view, Rectangle clip, double edge, Color left, Color right)
    {
        clip.setFill(new LinearGradient(edge - SWEEP_FEATHER / 2, 0, edge + SWEEP_FEATHER / 2, 0, false,
            CycleMethod.NO_CYCLE, new Stop(0, left), new Stop(1, right)));
        if(view.getClip() != clip) view.setClip(clip);
    }

    protected static double ease(double progress) { return progress * progress * (3 - 2 * progress); }

    protected static ImageView view(Image image, double width, double height)
    {
        ImageView view = new ImageView(image);
        view.setFitWidth(width);
        view.setFitHeight(height);
        return view;
    }
}
