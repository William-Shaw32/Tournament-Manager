package ui.dialog;

import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

/** Gives every dialog the app's own look. */
public final class DialogStyling
{
    private DialogStyling() {}

    /** Styles a dialog, and gives an alert the symbol for its type. */
    public static void apply(Dialog<?> dialog)
    {
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(DialogStyling.class.getResource("/css/dialogs.css").toExternalForm());
        pane.getStyleClass().add("space-dialog");

        if(dialog instanceof Alert alert)
        {
            // At some Windows display scales, the window otherwise opens with room for only one line of a message.
            pane.setMinHeight(Region.USE_PREF_SIZE);
            String symbol = switch(alert.getAlertType())
            {
                case CONFIRMATION -> "?";
                case ERROR -> "×";
                case WARNING -> "!";
                case INFORMATION -> "i";
                case NONE -> null;
            };
            if(symbol != null)
            {
                Label graphic = new Label(symbol);
                graphic.getStyleClass().add("alert-symbol");
                graphic.setAccessibleText(alert.getTitle());
                graphic.setMouseTransparent(true);
                alert.setGraphic(graphic);
            }
        }
    }
}
