package ui.input;

import javafx.scene.control.SpinnerValueFactory;

/** Steps through 0, 2, 3 and up to the number of players, since a playoff needs at least 2 of them. */
public final class PlayoffSpotsFactory extends SpinnerValueFactory.IntegerSpinnerValueFactory
{
    public PlayoffSpotsFactory()
    {
        super(0, 0, 0, 1);
    }

    @Override public void increment(int steps) { move(steps); }

    @Override public void decrement(int steps) { move(-(long)steps); }

    private void move(long steps)
    {
        long position = getValue() == 0 ? 0 : getValue() - 1L;
        position = Math.max(0, Math.min(Math.max(0, getMax() - 1L), position + steps));
        setValue(position == 0 ? 0 : (int)position + 1);
    }
}
