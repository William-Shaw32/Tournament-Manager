package ui.input;

import java.util.function.BooleanSupplier;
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
    private final BooleanSupplier locked;
    /** The score when the current hold began, or null when nothing is held. */
    private Integer heldFrom;
    private KeyCode heldKey;
    private int stepsTaken;

    /** @param scoreToWin The score that wins a game, or 0 when none is set */
    public ScoreSpinnerFactory(IntSupplier scoreToWin)
    {
        this(scoreToWin, () -> false);
    }

    /** A held arrow repeats on a timer even when the screen stops accepting input. */
    public ScoreSpinnerFactory(IntSupplier scoreToWin, BooleanSupplier locked)
    {
        super(0, Integer.MAX_VALUE, 0);
        this.scoreToWin = scoreToWin;
        this.locked = locked;
    }

    /** Reports a single step on release, once we know the press did not repeat. */
    public void install(Spinner<Integer> spinner, Runnable singleStep)
    {
        spinner.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(event.getButton() == MouseButton.PRIMARY && onArrow(spinner, event.getTarget())) begin(null);
        });
        spinner.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if(event.getButton() == MouseButton.PRIMARY && heldKey == null) release(singleStep);
        });
        spinner.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if(event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN) begin(event.getCode());
        });
        spinner.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if(event.getCode() == heldKey) release(singleStep);
        });
        // A hold that ends somewhere else, such as by switching windows, ends here too.
        spinner.focusedProperty().addListener((property, was, is) -> { if(!is) heldFrom = null; });
    }

    /** Repeated key presses belong to the original hold. A null key denotes a mouse press. */
    private void begin(KeyCode key)
    {
        if(heldFrom != null) return;
        heldFrom = getValue();
        heldKey = key;
        stepsTaken = 0;
    }

    /** Count attempts even when auto-repeat stops at the score to win. */
    private void release(Runnable singleStep)
    {
        boolean tapped = heldFrom != null && stepsTaken == 1 && Math.abs(getValue() - heldFrom) == 1;
        heldFrom = null;
        heldKey = null;
        if(tapped) singleStep.run();
    }

    @Override public void increment(int steps)
    {
        if(locked.getAsBoolean()) return;
        if(heldFrom != null) stepsTaken++;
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

    /** Stops a held down arrow during the celebration too. */
    @Override public void decrement(int steps)
    {
        if(locked.getAsBoolean()) return;
        if(heldFrom != null) stepsTaken++;
        super.decrement(steps);
    }

    private static boolean onArrow(Spinner<?> spinner, Object target)
    {
        for(Node node = target instanceof Node start ? start : null; node != null && node != spinner; node = node.getParent())
            if(node.getStyleClass().contains("increment-arrow-button")
                || node.getStyleClass().contains("decrement-arrow-button")) return true;
        return false;
    }
}
