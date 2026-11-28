package utilities;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;

/**
 * Chooses each new player's colour from a hand-picked space-funk palette, always taking the colour that stands
 * furthest apart from everyone already on the roster. A removed player's colour becomes free again, so it is
 * the first to be reused. Beyond the palette, new colours are siblings of the palette colours: always shifted
 * in hue, sometimes in shade as well, and never sharing a hue with anyone on the roster. Every colour is dark
 * enough for white text, and the search never runs out.
 */
public final class PlayerColours
{
    /**
     * Ten colours, each as vivid as the screen allows while staying dark enough for white text. The tangerine
     * alone is a little brighter, since dark orange looks like rust.
     */
    static final List<Color> PALETTE = List.of(
        Color.web("#d12c81"), // Hot Pink
        Color.web("#d92831"), // Laser Red
        // Orange only reads as orange when bright, so this one is lighter than the rest rather than looking rusty.
        // Its bold, shadowed white names keep a 3.1:1 contrast, above the 3:1 needed for large text.
        Color.web("#e87100"), // Neon Tangerine
        Color.web("#00853b"), // Neon Green
        Color.web("#008171"), // Teal Wave
        Color.web("#007e93"), // Electric Cyan
        Color.web("#0074b7"), // Starlight Blue
        Color.web("#6154ec"), // Ultraviolet
        Color.web("#9645dc"), // Cosmic Purple
        Color.web("#be2eb8")); // Magenta Pulse

    /** The brightest a colour may be, as relative luminance, for white text to stay readable on it. */
    static final double WHITE_TEXT_LUMINANCE_LIMIT = 0.18;
    /** How much a change of shade counts compared with a change of hue. */
    private static final double SHADE_WEIGHT = 0.35;
    /** How much the colour-blind difference adds to the full-vision one. */
    private static final double COLOUR_BLIND_SHARE = 0.3;
    /** The widest hue shift a sibling takes from its palette colour, in degrees. */
    private static final double SIBLING_REACH = 14;
    /** Shade changes a sibling may take alongside its hue shift, as OKLab lightness. */
    private static final double[] SIBLING_SHADES = {0, -0.06, 0.03};
    /**
     * The yellow and lime hues, in OKLCH degrees, that cannot be vivid while dark enough for white text and turn
     * brownish or olive instead. The palette leaves them out, and siblings never shift into them.
     */
    static final double YELLOW_START = 62, YELLOW_END = 138;
    /** Colours closer in hue than this, in degrees, count as sharing a hue. */
    private static final double SAME_HUE = 0.5;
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
     * @param firstHue A random hue, in degrees, that chooses which palette colour a new roster starts with
     * @return The colour whose closest neighbour on the roster is as far away as possible
     */
    public static Color next(List<Color> taken, double firstHue)
    {
        if(taken.isEmpty())
        {
            // A new roster starts with whichever palette colour is nearest the random hue.
            Color start = PALETTE.getFirst();
            for(Color colour : PALETTE)
                if(hueGap(hue(colour), firstHue) < hueGap(hue(start), firstHue)) start = colour;
            return start;
        }
        List<Seen> roster = new ArrayList<>(taken.size());
        List<Double> takenHues = new ArrayList<>(taken.size());
        for(Color colour : taken)
        {
            roster.add(seen(colour));
            takenHues.add(hue(colour));
        }

        // The palette comes first, including any colour a removed player has given back.
        List<Color> unused = new ArrayList<>();
        for(Color colour : PALETTE)
            if(!taken.contains(colour)) unused.add(colour);
        if(!unused.isEmpty())
            return furthest(unused, roster);

        // Then siblings of the palette colours, at finer hue steps whenever the coarser ones are all taken.
        for(double step = 2; ; step /= 2)
        {
            List<Color> siblings = new ArrayList<>();
            for(Color parent : PALETTE)
            {
                double[] lab = toOklab(linear(parent));
                double parentHue = hue(parent);
                for(double shift = step; shift <= SIBLING_REACH; shift += step)
                    for(double direction : new double[] {-1, 1})
                    {
                        double siblingHue = parentHue + direction * shift;
                        if(sharesHue(siblingHue, takenHues) || isYellow(siblingHue)) continue;
                        for(double shade : SIBLING_SHADES)
                            siblings.add(colour(lab[0] + shade, Math.hypot(lab[1], lab[2]), siblingHue));
                    }
            }
            if(!siblings.isEmpty())
                return furthest(siblings, roster);
        }
    }

    /** The candidate whose closest neighbour on the roster is furthest away. */
    private static Color furthest(List<Color> candidates, List<Seen> roster)
    {
        Color best = candidates.getFirst();
        double bestScore = -1;
        for(Color candidate : candidates)
        {
            double score = closest(candidate, roster);
            if(score > bestScore)
            {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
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

    /** Whether a hue falls in the yellow region the palette stays clear of. */
    static boolean isYellow(double hue)
    {
        double wrapped = (hue % 360 + 360) % 360;
        return wrapped > YELLOW_START && wrapped < YELLOW_END;
    }

    private static boolean sharesHue(double hue, List<Double> takenHues)
    {
        for(double taken : takenHues)
            if(hueGap(hue, taken) < SAME_HUE) return true;
        return false;
    }

    /** The difference between two hues around the colour wheel, in degrees. */
    private static double hueGap(double first, double second)
    {
        double gap = Math.abs(first - second) % 360;
        return Math.min(gap, 360 - gap);
    }

    /** A colour's hue in OKLCH, in degrees. */
    static double hue(Color colour)
    {
        double[] lab = toOklab(linear(colour));
        return (Math.toDegrees(Math.atan2(lab[2], lab[1])) + 360) % 360;
    }

    /** A colour as it looks with full colour vision and with each kind of colour blindness. */
    private static Seen seen(Color colour)
    {
        double[] linear = linear(colour);
        double[][] views = new double[1 + COLOUR_BLIND_VIEWS.length][];
        views[0] = toOklab(linear);
        for(int i = 0; i < COLOUR_BLIND_VIEWS.length; i++)
            views[i + 1] = toOklab(transform(COLOUR_BLIND_VIEWS[i], linear));
        return new Seen(views);
    }

    /**
     * The colour at a lightness, chroma and hue, made less vivid if the screen cannot show it and darker if
     * white text would not be readable on it
     */
    private static Color colour(double lightness, double chroma, double hue)
    {
        double radians = Math.toRadians(hue);
        double shade = lightness;
        double vividness = 0;
        for(; shade > 0.2; shade -= 0.005)
        {
            vividness = mostVivid(shade, chroma, radians);
            double[] rgb = toLinear(shade, vividness * Math.cos(radians), vividness * Math.sin(radians));
            if(luminance(rgb) <= WHITE_TEXT_LUMINANCE_LIMIT) break;
        }
        double[] rgb = toLinear(shade, vividness * Math.cos(radians), vividness * Math.sin(radians));
        return Color.color(toSrgb(rgb[0]), toSrgb(rgb[1]), toSrgb(rgb[2]));
    }

    /** The highest chroma up to the one wanted that the screen can show at this lightness and hue. */
    private static double mostVivid(double lightness, double chroma, double radians)
    {
        if(inGamut(lightness, chroma, radians)) return chroma;
        double low = 0, high = chroma;
        for(int i = 0; i < 30; i++)
        {
            double middle = (low + high) / 2;
            if(inGamut(lightness, middle, radians)) low = middle;
            else high = middle;
        }
        return low;
    }

    private static boolean inGamut(double lightness, double chroma, double radians)
    {
        double[] rgb = toLinear(lightness, chroma * Math.cos(radians), chroma * Math.sin(radians));
        return Math.min(rgb[0], Math.min(rgb[1], rgb[2])) >= 0 && Math.max(rgb[0], Math.max(rgb[1], rgb[2])) <= 1;
    }

    private static double luminance(double[] rgb)
    {
        return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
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

    private static double[] linear(Color colour)
    {
        return new double[] {toLinear(colour.getRed()), toLinear(colour.getGreen()), toLinear(colour.getBlue())};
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
