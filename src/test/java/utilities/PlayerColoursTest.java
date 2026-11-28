package utilities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks that player colours come from the palette first, stay readable, and never share a hue. */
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

    private static double hueGap(Color first, Color second)
    {
        double gap = Math.abs(PlayerColours.hue(first) - PlayerColours.hue(second)) % 360;
        return Math.min(gap, 360 - gap);
    }

    @Test public void theFirstTenPlayersGetTheWholePalette()
    {
        for(double firstHue : new double[] {0, 97, 211, 300})
        {
            List<Color> colours = roster(10, firstHue);
            assertEquals(new HashSet<>(PlayerColours.PALETTE), new HashSet<>(colours));
        }
    }

    @Test public void theRandomStartingHueChoosesTheFirstPaletteColour()
    {
        Color ultraviolet = Color.web("#6154ec");
        assertEquals(ultraviolet, PlayerColours.next(List.of(), PlayerColours.hue(ultraviolet) + 4));
    }

    @Test public void aRemovedPlayersColourIsTheFirstToBeReused()
    {
        List<Color> colours = roster(10, 30);
        Color removed = colours.remove(5);
        assertEquals(removed, PlayerColours.next(colours, 30));
    }

    @Test public void beyondThePaletteEveryColourStaysReadableWithItsOwnHue()
    {
        List<Color> colours = roster(60, 140);
        for(Color colour : colours.subList(10, colours.size()))
            assertTrue("White text stays readable", luminance(colour) <= PlayerColours.WHITE_TEXT_LUMINANCE_LIMIT + 1e-9);
        for(Color colour : PlayerColours.PALETTE)
            assertTrue("Bold white names stay readable on every palette colour",
                1.05 / (luminance(colour) + 0.05) >= 3.0);
        for(int i = 0; i < colours.size(); i++)
            for(int j = i + 1; j < colours.size(); j++)
                assertTrue("Players " + (i + 1) + " and " + (j + 1) + " share a hue", hueGap(colours.get(i), colours.get(j)) >= 0.4);
        for(Color colour : colours.subList(10, colours.size()))
            assertFalse("Siblings are new colours, not palette repeats", PlayerColours.PALETTE.contains(colour));
        for(Color colour : colours)
            assertFalse("No colour lands in the muddy yellow region: " + PlayerColours.hue(colour),
                PlayerColours.isYellow(PlayerColours.hue(colour)));
    }
}
