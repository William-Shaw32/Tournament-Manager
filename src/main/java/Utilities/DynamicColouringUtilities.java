package utilities;

import javafx.geometry.Insets;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;

/** Assigns player colours and derives the scoreboard and standings surfaces from them. */
public class DynamicColouringUtilities 
{
    private static final double[] ANCHOR_HUES = {25, 54, 133, 183, 218, 258, 312, 352};
    // Space the first four hues widely, then fill the gaps as the roster grows.
    private static final int[] HUE_ORDER = {3, 6, 0, 5, 2, 7, 4, 1};
    private static final double WHITE_TEXT_LUMINANCE_LIMIT = 0.18;
    private static final CornerRadii SCORE_CARD_RADIUS = new CornerRadii(11);
    private static final CornerRadii SCORE_CARD_FACE_RADIUS = new CornerRadii(10);
    private static final Insets SCORE_CARD_INSET = new Insets(1);
    private static final Color EDGE_LIGHT = Color.web("#c7e4ff");
    private static final Background EMPTY_SCORE_CARD = scoreCard(
        Color.web("#36506f"), gradient(Color.web("#19273f"), Color.web("#10192e")));
    
    /**
     * Assigns distinct colour families first, then subdivides the gaps between them.
     * @param n The number of colour generated so far
     * @param firstHue The random starting hue for this roster
     * @return The next colour in the sequence
     */
    public static Color generateNextColour(int n, double firstHue)
    {
        int anchor = HUE_ORDER[n % HUE_ORDER.length];
        double start = ANCHOR_HUES[anchor];
        double end = anchor + 1 == ANCHOR_HUES.length ? ANCHOR_HUES[0] + 360 : ANCHOR_HUES[anchor + 1];
        // Reverse the bits to visit each gap at its midpoint, quarter points, then eighth points.
        double fraction = Integer.toUnsignedLong(Integer.reverse(n / HUE_ORDER.length)) / (double) (1L << 32);
        double hue = firstHue + start - ANCHOR_HUES[HUE_ORDER[0]] + (end - start) * fraction;
        return limitLuminance(Color.hsb(hue, 0.76, 0.74), WHITE_TEXT_LUMINANCE_LIMIT);
    }

    public static Background emptyScoreCardBackground()
    {
        return EMPTY_SCORE_CARD;
    }

    /** Sweeps from a brighter neighbouring hue to a deeper shade while keeping names readable. */
    public static Background scoreCardBackground(Color playerColour)
    {
        LinearGradient face = playerGradient(playerColour, 1);
        Color highlight = face.getStops().getFirst().getColor();
        Color base = face.getStops().getLast().getColor();
        return scoreCard(gradient(highlight.interpolate(EDGE_LIGHT, 0.32), base), face);
    }

    /** Carries the scoreboard's hue sweep across the full standings row. */
    public static Background standingsBackground(Color playerColour)
    {
        return new Background(new BackgroundFill(playerGradient(playerColour, 0.89), CornerRadii.EMPTY, Insets.EMPTY));
    }

    private static LinearGradient playerGradient(Color playerColour, double intensity)
    {
        Color highlight = shade(playerColour, 14, 0.92, 0.78 * intensity, WHITE_TEXT_LUMINANCE_LIMIT * intensity);
        Color middle = shade(playerColour, 0, 1.05, 0.65 * intensity, 0.145 * intensity);
        Color base = shade(playerColour, -18, 1.08, 0.49 * intensity, 0.095 * intensity);
        return new LinearGradient(0, 0, 1, 0.85, true, CycleMethod.NO_CYCLE,
            new Stop(0, highlight), new Stop(0.46, middle), new Stop(1, base));
    }

    private static Background scoreCard(Paint edge, Paint face)
    {
        return new Background(new BackgroundFill(edge, SCORE_CARD_RADIUS, Insets.EMPTY),
            new BackgroundFill(face, SCORE_CARD_FACE_RADIUS, SCORE_CARD_INSET));
    }

    private static LinearGradient gradient(Color highlight, Color base)
    {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, highlight), new Stop(1, base));
    }

    private static Color shade(Color colour, double hueOffset, double saturationScale, double brightness, double maxLuminance)
    {
        return limitLuminance(Color.hsb(colour.getHue() + hueOffset,
            Math.min(1, colour.getSaturation() * saturationScale), brightness), maxLuminance);
    }

    private static Color limitLuminance(Color colour, double maxLuminance)
    {
        double red = toLinear(colour.getRed());
        double green = toLinear(colour.getGreen());
        double blue = toLinear(colour.getBlue());
        double luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue;
        // Scale linear channels together to keep the brightest shades readable.
        if(luminance > maxLuminance)
        {
            double scale = maxLuminance / luminance;
            return Color.color(toSrgb(red * scale), toSrgb(green * scale), toSrgb(blue * scale));
        }
        return colour;
    }

    private static double toLinear(double channel)
    {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static double toSrgb(double channel)
    {
        return channel <= 0.0031308 ? 12.92 * channel : 1.055 * Math.pow(channel, 1.0 / 2.4) - 0.055;
    }
}   
