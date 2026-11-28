package utilities;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;

/**
 * Chooses each new player's colour to stand apart as far as possible from the colours already on the roster.
 * Every colour shares one vividness, so the set reads as a single family, and takes one of two close lightness
 * levels, both dark enough for white text. Distance is measured in OKLab, where equal distances look equally
 * different, and also as seen with red or green colour blindness, so no pair only differs to some players.
 * The search never runs out: it always finds the biggest gap left, including one a removed player leaves.
 */
public final class PlayerColours
{
    /** The deeper and brighter shades every colour is drawn at, as OKLab lightness. */
    private static final double[] LIGHTNESS_LEVELS = {0.54, 0.45};
    /** The shared vividness, as OKLab chroma. Hues the screen cannot show this vividly come as close as they can. */
    private static final double TARGET_CHROMA = 0.13;
    /** How much a change of shade counts compared with a change of hue. */
    private static final double SHADE_WEIGHT = 0.35;
    /** How much the colour-blind difference adds to the full-vision one. */
    private static final double COLOUR_BLIND_SHARE = 0.3;
    /** Hue steps tried in the first, coarse search, before the best one is refined. */
    private static final int HUE_STEPS = 360;
    /** Linear RGB as seen with protanopia and deuteranopia (Machado, Oliveira and Fernandes, 2009). */
    private static final double[][][] COLOUR_BLIND_VIEWS = {
        {{0.152286, 1.052583, -0.204868}, {0.114503, 0.786281, 0.099216}, {-0.003882, -0.048116, 1.051998}},
        {{0.367322, 0.860646, -0.227968}, {0.280085, 0.672501, 0.047413}, {-0.011820, 0.042940, 0.968881}}};

    private PlayerColours() {}

    /** A colour in OKLab, with how it looks to each kind of vision. */
    private record Seen(double[][] views) {}

    /**
     * Picks the next player's colour
     * @param taken The colours of the players already on the roster
     * @param firstHue The hue, in degrees, for the first player of a roster
     * @return The colour whose closest neighbour on the roster is as far away as possible
     */
    public static Color next(List<Color> taken, double firstHue)
    {
        if(taken.isEmpty())
            return colour(LIGHTNESS_LEVELS[0], firstHue);
        List<Seen> roster = new ArrayList<>(taken.size());
        for(Color colour : taken) roster.add(seen(colour));

        // A coarse pass over every hue at both shades finds the biggest gap.
        int bestLevel = 0;
        double bestHue = firstHue;
        double bestScore = -1;
        for(int level = 0; level < LIGHTNESS_LEVELS.length; level++)
            for(int step = 0; step < HUE_STEPS; step++)
            {
                double hue = firstHue + step * 360.0 / HUE_STEPS;
                double score = closest(colour(LIGHTNESS_LEVELS[level], hue), roster);
                if(score > bestScore)
                {
                    bestScore = score;
                    bestLevel = level;
                    bestHue = hue;
                }
            }
        // Then the hue is refined continuously within that gap, halving the step each time.
        for(double step = 360.0 / HUE_STEPS / 2; step > 0.01; step /= 2)
            for(double hue : new double[] {bestHue - step, bestHue + step})
            {
                double score = closest(colour(LIGHTNESS_LEVELS[bestLevel], hue), roster);
                if(score > bestScore)
                {
                    bestScore = score;
                    bestHue = hue;
                }
            }
        return colour(LIGHTNESS_LEVELS[bestLevel], bestHue);
    }

    /**
     * How far a colour is from its closest neighbour on the roster. Hue matters most: a change of shade counts
     * for less, since two shades of one hue still read as the same colour. How far apart the pair stays with
     * red or green colour blindness adds a smaller share, so it settles close calls without steering every pick.
     */
    private static double closest(Color candidate, List<Seen> roster)
    {
        Seen seen = seen(candidate);
        double closest = Double.MAX_VALUE;
        for(Seen other : roster)
        {
            double colourBlind = Double.MAX_VALUE;
            for(int view = 1; view < seen.views().length; view++)
                colourBlind = Math.min(colourBlind, distance(seen.views()[view], other.views()[view]));
            closest = Math.min(closest, distance(seen.views()[0], other.views()[0]) + COLOUR_BLIND_SHARE * colourBlind);
        }
        return closest;
    }

    /** A colour as it looks with full colour vision and with each kind of colour blindness. */
    private static Seen seen(Color colour)
    {
        double[] linear = {toLinear(colour.getRed()), toLinear(colour.getGreen()), toLinear(colour.getBlue())};
        double[][] views = new double[1 + COLOUR_BLIND_VIEWS.length][];
        views[0] = toOklab(linear);
        for(int i = 0; i < COLOUR_BLIND_VIEWS.length; i++)
            views[i + 1] = toOklab(transform(COLOUR_BLIND_VIEWS[i], linear));
        return new Seen(views);
    }

    /** The colour at a lightness level and hue, as vivid as the shared chroma, or as the screen allows. */
    static Color colour(double lightness, double hue)
    {
        double radians = Math.toRadians(hue);
        double low = 0, high = TARGET_CHROMA;
        if(inGamut(lightness, high, radians)) low = high;
        else
            for(int i = 0; i < 30; i++)
            {
                double middle = (low + high) / 2;
                if(inGamut(lightness, middle, radians)) low = middle;
                else high = middle;
            }
        double[] linear = toLinear(lightness, low * Math.cos(radians), low * Math.sin(radians));
        return Color.color(toSrgb(linear[0]), toSrgb(linear[1]), toSrgb(linear[2]));
    }

    private static boolean inGamut(double lightness, double chroma, double radians)
    {
        double[] linear = toLinear(lightness, chroma * Math.cos(radians), chroma * Math.sin(radians));
        return Math.min(linear[0], Math.min(linear[1], linear[2])) >= 0
            && Math.max(linear[0], Math.max(linear[1], linear[2])) <= 1;
    }

    private static double distance(double[] first, double[] second)
    {
        double l = SHADE_WEIGHT * (first[0] - second[0]), a = first[1] - second[1], b = first[2] - second[2];
        return Math.sqrt(l * l + a * a + b * b);
    }

    private static double[] transform(double[][] matrix, double[] linear)
    {
        double[] result = new double[3];
        for(int row = 0; row < 3; row++)
            result[row] = Math.clamp(matrix[row][0] * linear[0] + matrix[row][1] * linear[1]
                + matrix[row][2] * linear[2], 0, 1);
        return result;
    }

    /** Linear RGB to OKLab (Björn Ottosson, 2020). */
    private static double[] toOklab(double[] linear)
    {
        double l = Math.cbrt(0.4122214708 * linear[0] + 0.5363325363 * linear[1] + 0.0514459929 * linear[2]);
        double m = Math.cbrt(0.2119034982 * linear[0] + 0.6806995451 * linear[1] + 0.1073969566 * linear[2]);
        double s = Math.cbrt(0.0883024619 * linear[0] + 0.2817188376 * linear[1] + 0.6299787005 * linear[2]);
        return new double[] {
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s};
    }

    /** OKLab to linear RGB. */
    private static double[] toLinear(double lightness, double a, double b)
    {
        double l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(lightness - 0.0894841775 * a - 1.2914855480 * b, 3);
        return new double[] {
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s};
    }

    private static double toLinear(double channel)
    {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static double toSrgb(double channel)
    {
        double clamped = Math.clamp(channel, 0, 1);
        return clamped <= 0.0031308 ? 12.92 * clamped : 1.055 * Math.pow(clamped, 1.0 / 2.4) - 0.055;
    }
}
