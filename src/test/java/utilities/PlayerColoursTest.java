package utilities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks that player colours stay readable, consistent, and as far apart as the roster allows. */
public class PlayerColoursTest
{
    /** Builds a roster's colours one player at a time. */
    private static List<Color> roster(int size, double firstHue)
    {
        List<Color> colours = new ArrayList<>();
        for(int i = 0; i < size; i++) colours.add(PlayerColours.next(colours, firstHue));
        return colours;
    }

    private static double luminance(Color colour)
    {
        return 0.2126 * linear(colour.getRed()) + 0.7152 * linear(colour.getGreen()) + 0.0722 * linear(colour.getBlue());
    }

    private static double linear(double channel)
    {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    /** OKLab lightness, which is how the two shades are defined. */
    private static double lightness(Color colour)
    {
        double r = linear(colour.getRed()), g = linear(colour.getGreen()), b = linear(colour.getBlue());
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s;
    }

    @Test public void everyColourKeepsWhiteTextReadableAndUsesOneOfTwoShades()
    {
        for(double firstHue : new double[] {0, 97, 211})
            for(Color colour : roster(40, firstHue))
            {
                assertTrue("White text stays readable", luminance(colour) <= 0.18);
                double shade = lightness(colour);
                assertTrue("Each colour is one of the two shades: " + shade,
                    Math.abs(shade - 0.54) < 0.002 || Math.abs(shade - 0.45) < 0.002);
            }
    }

    @Test public void theFirstColourFollowsTheRandomStartingHue()
    {
        assertEquals(PlayerColours.colour(0.54, 140), PlayerColours.next(List.of(), 140));
    }

    @Test public void aNewPlayerFillsTheGapLeftByARemovedOne()
    {
        List<Color> colours = roster(8, 30);
        Color removed = colours.remove(3);
        Color refill = PlayerColours.next(colours, 30);
        Color elsewhere = colours.getFirst();
        assertTrue("The newcomer lands near the colour that left, not beside someone still playing",
            distance(refill, removed) < distance(refill, elsewhere));
    }

    @Test public void largerRostersKeepTheirColoursApart()
    {
        for(int size : new int[] {4, 8, 12, 20})
        {
            List<Color> colours = roster(size, 63);
            double closest = Double.MAX_VALUE;
            for(int i = 0; i < colours.size(); i++)
                for(int j = i + 1; j < colours.size(); j++)
                    closest = Math.min(closest, distance(colours.get(i), colours.get(j)));
            assertTrue("No two of " + size + " colours are near duplicates: " + closest, closest > 0.03);
        }
    }

    /** Plain RGB distance, enough to tell which colour is nearer. */
    private static double distance(Color first, Color second)
    {
        double r = first.getRed() - second.getRed(), g = first.getGreen() - second.getGreen(),
            b = first.getBlue() - second.getBlue();
        return Math.sqrt(r * r + g * g + b * b);
    }
}
