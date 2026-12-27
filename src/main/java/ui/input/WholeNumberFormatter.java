package ui.input;

import javafx.scene.control.TextFormatter;

/** Lets a text field hold only digits, and only a number small enough to be a score. */
public final class WholeNumberFormatter extends TextFormatter<String>
{
    public WholeNumberFormatter()
    {
        super(change -> isWholeNumber(change.getControlNewText()) ? change : null);
    }

    /** Whether text is empty or a whole number that is not too large to store. */
    private static boolean isWholeNumber(String text)
    {
        if(text.isEmpty()) return true;
        if(!text.matches("\\d*")) return false;
        try
        {
            Integer.parseInt(text);
            return true;
        }
        catch(NumberFormatException exception)
        {
            return false;
        }
    }
}
