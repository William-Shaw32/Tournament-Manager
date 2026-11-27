package utilities;

import java.util.OptionalInt;
import java.util.function.Consumer;
import data_classes.ScheduleFeasibility;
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

/** Three stable choices, including visible unavailable options, before adding a live player. */
public final class AddPlayerDialog extends Dialog<Integer>
{
    public AddPlayerDialog(ScheduleFeasibility.Options options, int currentGamesEach, int playerCount,
        int playoffGames, int completedGames)
    {
        this(options, currentGamesEach, playerCount, playoffGames, completedGames, false);
    }

    public AddPlayerDialog(ScheduleFeasibility.Options options, int currentGamesEach, int playerCount,
        int playoffGames, int completedGames, boolean removing)
    {
        this(options, currentGamesEach, playerCount, playoffGames, completedGames,
            removing ? "Remove Player" : "Add Player");
    }

    public AddPlayerDialog(ScheduleFeasibility.Options options, int currentGamesEach, int playerCount,
        int playoffGames, int completedGames, String action)
    {
        setTitle(action);
        boolean adjusting = action.equals("Adjust Games Each");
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

    /** Places help in the header and gives it the dialog as its owner. */
    public void setRosterInfoAction(Consumer<Window> openInfo)
    {
        setInfoAction("rosterChangesInfoButton", "About roster changes", openInfo);
    }

    /**
     * Places an info button in the header that opens help with the dialog as its owner
     * @param id The button's id
     * @param about What the help is about, for its tooltip and screen readers
     */
    public void setInfoAction(String id, String about, Consumer<Window> openInfo)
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
