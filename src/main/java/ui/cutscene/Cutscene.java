package ui.cutscene;

import javafx.stage.Stage;

/** A full ceremony in its own window. It reports that it has finished exactly once, however it ends. */
interface Cutscene
{
    /** Opens the window and starts the ceremony. */
    void show(Stage window);

    /** Ends the ceremony right away, such as when its window closes. */
    void dismiss();
}
