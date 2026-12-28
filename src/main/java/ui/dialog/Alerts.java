package ui.dialog;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

/** The app's short messages and questions, styled to match the rest of it. */
public final class Alerts
{
    private Alerts() {}

    /** A message with only the usual buttons for its type. */
    public static Alert message(Alert.AlertType type, String title, String header, String content)
    {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        DialogStyling.apply(alert);
        return alert;
    }

    /** Explains why something cannot be done right now. */
    public static Alert blocked(String reason)
    {
        Alert alert = message(Alert.AlertType.WARNING, "Warning", null, reason);
        alert.getButtonTypes().setAll(new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE));
        return alert;
    }

    /** Asks before ending a tournament early. Yes is the only answer that is not a cancel. */
    public static Alert endEarly()
    {
        Alert alert = message(Alert.AlertType.WARNING, "Warning",
            "There are still games remaining",
            "Are you sure you want to end the tournament?");
        alert.getButtonTypes().setAll(new ButtonType("Yes", ButtonBar.ButtonData.YES),
            new ButtonType("No", ButtonBar.ButtonData.CANCEL_CLOSE));
        return alert;
    }

    /** Asks whether to clear the player stats, with Clear as Yes and Keep as No. */
    public static Alert clearStats()
    {
        return choice("End Tournament", "Player Stats", "Would you like to clear the player stats?", "Clear", "Keep");
    }

    /** Asks whether to seed a tournament with no round robin at random, with Shuffle as Yes and Preserve as No. */
    public static Alert shuffleSeeds()
    {
        return choice("Playoff Seeding", "Shuffle Player Rankings?",
            "You are playing a tournament with no round robin. Would you like to shuffle the player rankings so that the playoff bracket is seeded randomly?",
            "Shuffle", "Preserve");
    }

    /** Asks before restarting into a new version. Update is the only answer that is not a cancel. */
    public static Alert confirmUpdate()
    {
        Alert alert = message(Alert.AlertType.WARNING, "Update", null,
            "The app will restart, and your players and schedule won't be saved.");
        alert.getButtonTypes().setAll(new ButtonType("Update", ButtonBar.ButtonData.YES),
            new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE));
        return alert;
    }

    private static Alert choice(String title, String header, String content, String yes, String no)
    {
        Alert alert = message(Alert.AlertType.CONFIRMATION, title, header, content);
        alert.getButtonTypes().setAll(new ButtonType(yes, ButtonBar.ButtonData.YES),
            new ButtonType(no, ButtonBar.ButtonData.NO),
            new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE));
        return alert;
    }
}
