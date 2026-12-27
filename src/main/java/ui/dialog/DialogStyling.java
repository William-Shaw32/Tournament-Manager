package ui.dialog;

import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;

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
