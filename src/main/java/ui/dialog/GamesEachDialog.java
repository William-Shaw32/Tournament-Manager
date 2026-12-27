package ui.dialog;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import model.Schedule;
import model.ScheduleFeasibility;
import ui.help.HelpDatapad;
import ui.help.HelpTopic;
import ui.motion.ViewerPortal;

/**
 * Asks how many round robin games each player should have after a change partway through a tournament. The
 * three choices stay in place, with any that cannot be scheduled shown as unavailable.
 */
public final class GamesEachDialog extends Dialog<Integer>
{
    /** The change being made, named the way its button is. */
    public enum Purpose
    {
        ADD_PLAYER("Add Player"), REMOVE_PLAYER("Remove Player"), ADJUST_LENGTH("Adjust Games Each");

        private final String action;

        Purpose(String action) { this.action = action; }
    }

    /**
     * Shows the dialog and waits for an answer, with help on the change one click away
     * @param options The lengths that can be scheduled
     * @param playerCount How many players there will be
     * @param schedule The schedule the change starts from
     * @return The chosen length, or empty when cancelled
     */
    public static Optional<Integer> ask(Window owner, Purpose purpose, ScheduleFeasibility.Options options,
        int currentGamesEach, int playerCount, Schedule schedule)
    {
        int playoffGames = schedule.getPlayoffRounds().stream().mapToInt(round -> round.getGames().size()).sum();
        GamesEachDialog dialog = new GamesEachDialog(purpose, options, currentGamesEach, playerCount, playoffGames,
            schedule.getCountedGamesPlayed());
        dialog.initOwner(owner);
        if(purpose == Purpose.ADJUST_LENGTH)
            // Help opens on the Round Robin page, already down at the section on changing Games Each.
            dialog.addInfoButton("adjustGamesEachInfoButton", "About changing Games Each", window -> {
                HelpDatapad.close(owner);
                HelpDatapad.show(window, HelpTopic.ROUND_ROBIN, "Changing Games Each");
            });
        else
            dialog.addInfoButton("rosterChangesInfoButton", "About roster changes", window -> {
                HelpDatapad.close(owner);
                HelpDatapad.show(window, HelpTopic.ROSTER_CHANGES);
            });
        return ViewerPortal.showAndWait(dialog);
    }

    /**
     * @param playoffGames How many playoff games follow the round robin
     * @param completedGames How many games have been played and still count
     */
    public GamesEachDialog(Purpose purpose, ScheduleFeasibility.Options options, int currentGamesEach, int playerCount,
        int playoffGames, int completedGames)
    {
        String action = purpose.action;
        boolean adjusting = purpose == Purpose.ADJUST_LENGTH;
        setTitle(action);
        setHeaderText(adjusting ? action : action + ": Adjust Games Each");
        DialogStyling.apply(this);
        getDialogPane().getStylesheets().add(getClass().getResource("/css/roster-dialog.css").toExternalForm());
        getDialogPane().getStyleClass().add("add-player-dialog");
        ButtonType add = new ButtonType(adjusting ? "Select" : action, ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().setAll(add, ButtonType.CANCEL);

        ToggleGroup choices = new ToggleGroup();
        ToggleButton shorter = option("shorter", "Fewer", options.lower(), -1, playerCount, playoffGames, completedGames, choices);
        ToggleButton same = option("same", "Same", options.current(), currentGamesEach, playerCount, playoffGames, completedGames, choices);
        ToggleButton longer = option("longer", "More", options.higher(), -1, playerCount, playoffGames, completedGames, choices);
        HBox cards = new HBox(16, column("Fewer", shorter), column("Same", same), column("More", longer));
        cards.getStyleClass().add("length-choices");
        cards.setAlignment(Pos.CENTER);
        getDialogPane().setContent(cards);
        if(!same.isDisabled()) same.setSelected(true);
        else if(!longer.isDisabled()) longer.setSelected(true);
        else if(!shorter.isDisabled()) shorter.setSelected(true);
        getDialogPane().lookupButton(add).disableProperty().bind(choices.selectedToggleProperty().isNull());
        setResultConverter(button -> button == add && choices.getSelectedToggle() != null
            ? (Integer)choices.getSelectedToggle().getUserData() : null);
    }

    /** Places an info button in the header that opens help with the dialog as its owner. */
    private void addInfoButton(String id, String about, Consumer<Window> openInfo)
    {
        Button info = new Button("i");
        info.setId(id);
        info.getStyleClass().add("info-button");
        info.setAccessibleText(about);
        info.setTooltip(new Tooltip(about));
        info.setOnAction(event -> openInfo.accept(info.getScene().getWindow()));
        getDialogPane().getStylesheets().add(getClass().getResource("/css/info-button.css").toExternalForm());
        setGraphic(info);
    }

    private VBox column(String title, ToggleButton card)
    {
        Label heading = new Label(title);
        heading.getStyleClass().add("length-heading");
        if(card.isDisabled()) heading.getStyleClass().add("length-heading-unavailable");
        VBox column = new VBox(11, heading, card);
        column.setAlignment(Pos.TOP_CENTER);
        return column;
    }

    /**
     * Creates the card for one length
     * @param gamesEach The length on offer, or empty when none works, which leaves the card disabled
     * @param playoffs The number of playoff games to come, which count toward the games remaining
     */
    private ToggleButton option(String id, String title, OptionalInt gamesEach, int fallbackGamesEach,
        int players, int playoffs, int completedGames, ToggleGroup group)
    {
        ToggleButton card = new ToggleButton();
        card.setId("length-" + id);
        card.getStyleClass().add("length-option");
        card.setToggleGroup(group);
        card.setMinWidth(190);
        card.setPrefWidth(190);
        card.setMinHeight(132);
        int displayedGamesEach = gamesEach.orElse(-1);
        Label each = new Label(displayedGamesEach >= 0 ? displayedGamesEach
            + (displayedGamesEach == 1 ? " Game Each" : " Games Each") : "");
        each.getStyleClass().add("length-each");
        each.setVisible(displayedGamesEach >= 0);
        each.setManaged(displayedGamesEach >= 0);
        Label total = new Label(gamesEach.isPresent()
            ? ((long)players * gamesEach.getAsInt() / 2 + playoffs - completedGames) + " Remaining Games" : "No Valid Schedules");
        total.getStyleClass().add("length-total");
        VBox text = new VBox(8, each, total);
        text.setAlignment(Pos.CENTER_LEFT);
        text.setMouseTransparent(true);
        card.setGraphic(text);
        card.setDisable(gamesEach.isEmpty());
        if(gamesEach.isPresent()) card.setUserData(gamesEach.getAsInt());
        card.setAccessibleText(title + ": " + (displayedGamesEach >= 0 ? each.getText() + ", " : "")
            + total.getText());
        return card;
    }
}
