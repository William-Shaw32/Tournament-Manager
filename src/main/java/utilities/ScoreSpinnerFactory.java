package utilities;

import java.util.function.IntSupplier;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

/**
 * Counts a player's score from zero up. Holding the up arrow, or the Up key, from below the score to win
 * stops there, so a finished game can be entered quickly: hold the winner's score and it lands on the
 * score to win. Holding again from there keeps going. Single steps, going down, and an empty score to
 * win are not affected.
 */
public final class ScoreSpinnerFactory extends SpinnerValueFactory.IntegerSpinnerValueFactory
{
    private final IntSupplier scoreToWin;
    /** The score when the current hold began, or null when nothing is held. */
    private Integer heldFrom;

    /** @param scoreToWin The score that wins a game, or 0 when none is set */
    public ScoreSpinnerFactory(IntSupplier scoreToWin)
    {
        super(0, Integer.MAX_VALUE, 0);
        this.scoreToWin = scoreToWin;
    }

    /** Watches this spinner for holds on its up arrow or the Up key. */
    public void install(Spinner<Integer> spinner)
    {
        spinner.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(event.getButton() == MouseButton.PRIMARY && onUpArrow(spinner, event.getTarget())) heldFrom = getValue();
        });
        spinner.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> heldFrom = null);
        spinner.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            // A held key repeats its press, so only the first press marks where the hold began.
            if(event.getCode() == KeyCode.UP && heldFrom == null) heldFrom = getValue();
        });
        spinner.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if(event.getCode() == KeyCode.UP) heldFrom = null;
        });
        // A hold that ends somewhere else, such as by switching windows, ends here too.
        spinner.focusedProperty().addListener((property, was, is) -> { if(!is) heldFrom = null; });
    }

    @Override public void increment(int steps)
    {
        int target = scoreToWin.getAsInt();
        Integer value = getValue();
        if(heldFrom == null || target <= 0 || heldFrom >= target || value == null)
        {
            super.increment(steps);
            return;
        }
        // A hold that started below the score to win stops on it.
        if(value >= target) return;
        setValue(Math.min(target, value + steps * getAmountToStepBy()));
    }

    private static boolean onUpArrow(Spinner<?> spinner, Object target)
    {
        for(Node node = target instanceof Node start ? start : null; node != null && node != spinner; node = node.getParent())
            if(node.getStyleClass().contains("increment-arrow-button")) return true;
        return false;
    }
}
