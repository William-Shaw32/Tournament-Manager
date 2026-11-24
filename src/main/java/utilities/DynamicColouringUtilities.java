package utilities;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;

/** Assigns player colours and lights the scoreboard, standings, and bracket surfaces. */
public class DynamicColouringUtilities 
{
    private static final double[] ANCHOR_HUES = {25, 54, 133, 183, 218, 258, 312, 352};
    // Space the first four hues widely, then fill the gaps as the roster grows.
    private static final int[] HUE_ORDER = {3, 6, 0, 5, 2, 7, 4, 1};
    private static final double WHITE_TEXT_LUMINANCE_LIMIT = 0.18;
    private static final CornerRadii SCORE_CARD_RADIUS = new CornerRadii(11);
    private static final CornerRadii SCORE_CARD_FACE_RADIUS = new CornerRadii(10);
    private static final Insets SCORE_CARD_INSET = new Insets(1);
    private static final CornerRadii BRACKET_CARD_RADIUS = new CornerRadii(4);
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

    public static Background scoreCardBackground(Color playerColour)
    {
        Color edge = playerColour.interpolate(EDGE_LIGHT, 0.32);
        var fills = new ArrayList<BackgroundFill>(5);
        fills.add(new BackgroundFill(gradient(edge, edge.deriveColor(0, 1, 0.42, 1)),
            SCORE_CARD_RADIUS, Insets.EMPTY));
        fills.addAll(List.of(playerLighting(playerColour, SCORE_CARD_FACE_RADIUS, SCORE_CARD_INSET)));
        return new Background(fills, List.of());
    }

    public static Background bracketCardBackground(Color playerColour)
    {
        return new Background(playerLighting(playerColour, BRACKET_CARD_RADIUS, Insets.EMPTY));
    }

    /** Lights an ordinary standings row from its left edge in the player's colour. */
    public static Background standingsBackground(Color playerColour)
    {
        return new Background(playerLighting(playerColour, CornerRadii.EMPTY, Insets.EMPTY));
    }

    private static BackgroundFill[] playerLighting(Color playerColour, CornerRadii radius, Insets insets)
    {
        Color rail = playerColour.interpolate(EDGE_LIGHT, 0.36);
        Color light = limitLuminance(playerColour.deriveColor(0, 0.94, 1.26, 1), 0.28);
        Color shadow = Color.web("#211d38").interpolate(playerColour, 0.14);
        return litFills(rail, light, shadow, rowGlow(light, 0.025), radius, insets);
    }

    static Background standingsBackground(Color edge, Color light, Color shadow, double lightOrigin)
    {
        Color medalLight = limitLuminance(light.deriveColor(0, 1, 1.17, 1), 0.28);
        var halo = rowGlow(medalLight, lightOrigin);
        return new Background(litFills(edge, light, shadow, halo, CornerRadii.EMPTY, Insets.EMPTY));
    }

    private static RadialGradient rowGlow(Color light, double origin)
    {
        // The light reaches the same point near the far edge, wherever it originates.
        return new RadialGradient(0, 0, origin, 0.52, 0.975 - origin, true, CycleMethod.NO_CYCLE,
            new Stop(0, light.deriveColor(0, 1, 1, 0.86)),
            new Stop(0.42, light.deriveColor(0, 1, 1, 0.57)),
            new Stop(0.81, light.deriveColor(0, 1, 1, 0.22)), new Stop(1, Color.TRANSPARENT));
    }

    private static BackgroundFill[] litFills(Color edge, Color light, Color shadow, RadialGradient halo,
        CornerRadii radius, Insets insets)
    {
        var surface = new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, shadow), new Stop(0.61, Color.web("#1a1830")), new Stop(1, Color.web("#141b32")));
        var reflections = new LinearGradient(0, 1, 0.81, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0.10, Color.TRANSPARENT), new Stop(0.17, edge.deriveColor(0, 1, 1, 0.11)),
            new Stop(0.21, Color.TRANSPARENT), new Stop(0.26, Color.TRANSPARENT),
            new Stop(0.265, edge.deriveColor(0, 1, 1, 0.14)), new Stop(0.28, Color.TRANSPARENT));
        var rail = new LinearGradient(0, 0, 4, 0, false, CycleMethod.NO_CYCLE,
            new Stop(0, light), new Stop(0.46, edge), new Stop(0.7, light), new Stop(1, Color.TRANSPARENT));
        return new BackgroundFill[]{
            new BackgroundFill(surface, radius, insets), new BackgroundFill(halo, radius, insets),
            new BackgroundFill(reflections, radius, insets), new BackgroundFill(rail, radius, insets)
        };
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
