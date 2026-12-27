package ui.main;

import ui.dialog.DialogStyling;
import ui.style.DynamicColouringUtilities;
import ui.style.TrophyUtilities;
import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.util.Duration;
import javafx.scene.shape.Rectangle;
import java.util.function.IntSupplier;

import model.Game;
import model.Player;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Background;
import javafx.util.converter.DefaultStringConverter;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.control.TextField;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableView;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableColumn;
import javafx.event.EventHandler;

/**
 * This class contains static utility functions to support the Main Controller class
 * @author William Shaw
 */
public class MainControllerUtilities 
{
    public static final int MIN_GAME_ROWS = 6;

    // Pseudo css class for when the schedule list-view is put into edit mode
    private static final PseudoClass EDIT_MODE = PseudoClass.getPseudoClass("edit-mode");
    private static final PseudoClass PODIUM_ROW = PseudoClass.getPseudoClass("podium");
    private static final Background ELIMINATED_BACKGROUND =
        DynamicColouringUtilities.standingsBackground(Color.web("#52606b"));
    private static final Background[] PODIUM_BACKGROUNDS = {
        null,
        createMedalBackground("#ffe173", "#bca03d", "#30213d"),
        createMedalBackground("#bceeff", "#4987b8", "#252741"),
        createMedalBackground("#ffb785", "#b5634e", "#392138")
    };

    /** Shared title and light streaks for the read-only tournament views. */
    public static HBox createViewerHeading(String text)
    {
        Label title = new Label(text);
        title.getStyleClass().add("viewer-title");
        Region leftStreak = new Region();
        leftStreak.getStyleClass().addAll("viewer-streak", "viewer-streak-left");
        Region rightStreak = new Region();
        rightStreak.getStyleClass().addAll("viewer-streak", "viewer-streak-right");
        HBox heading = new HBox(15, leftStreak, title, rightStreak);
        heading.setAlignment(Pos.CENTER);
        heading.getStyleClass().add("viewer-heading");
        return heading;
    }

    /**
     * Gets a subtle edge marker for a placement game
     * @param placement 1 for the championship or 3 for the third place game
     * @return Gold or bronze for a placement game, or null for an ordinary game
     */
    public static Color getPlacementGameAccent(int placement)
    {
        if(placement == 1)
            return Color.web("#c9a24d");
        if(placement == 3)
            return Color.web("#bf805b");
        return null;
    }

    /**
     * This function configures the score to win text field
     * In particular it configures the text field to only accept decimal input
     * @param scoreToWinTextField The score to win text field
     */
    public static void configureScoreToWinTextField(TextField scoreToWinTextField)
    {
        TextFormatter<String> formatter = new TextFormatter<>(change ->
        {
            String text = change.getControlNewText();
            if(text.isEmpty())
                return change;
            if(!text.matches("\\d*"))
                return null;
            // Rejects numbers that cannot be stored as a score before the text listener receives them
            try
            {
                Integer.parseInt(text);
                return change;
            }
            catch(NumberFormatException exception)
            {
                return null;
            }
        });
        scoreToWinTextField.setTextFormatter(formatter);
    }

    /**
     * This function configures the player spinners
     * In particular they are configured as integer spinners which cannot go below 0 and start at 0,
     * and holding one up from below the score to win stops on it
     * @param spinner1 The spinner for playerA
     * @param spinner2 The spinner for playerB
     * @param scoreToWin The score that wins a game, or 0 when none is set
     */
    public static void configurePlayerSpinners(Spinner<Integer> spinner1, Spinner<Integer> spinner2, IntSupplier scoreToWin)
    {
        for(Spinner<Integer> spinner : List.of(spinner1, spinner2))
        {
            ScoreSpinnerFactory factory = new ScoreSpinnerFactory(scoreToWin);
            spinner.setValueFactory(factory);
            factory.install(spinner);
        }
    }

    /**
     * This function configures the behaviour of the players advancing spinner
     * It starts at 0 for no playoffs and skips 1 because a playoff needs at least 2 players
     * @param playersAdvancingSpinner The players advancing spinner UI element
     */
    public static void configurePlayersAdvancingSpinner(Spinner<Integer> playersAdvancingSpinner)
    {
        playersAdvancingSpinner.setValueFactory(
            new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 0, 0, 1)
            {
                /**
                 * Increments the qualifying count while skipping 1
                 * @param steps The number of spinner steps
                 */
                @Override
                public void increment(int steps)
                {
                    move(steps);
                }

                /**
                 * Decrements the qualifying count while skipping 1
                 * @param steps The number of spinner steps
                 */
                @Override
                public void decrement(int steps)
                {
                    move(-(long)steps);
                }

                /**
                 * Moves through 0, 2, 3 and subsequent valid values without exceeding the player count
                 * @param steps The signed number of spinner steps
                 */
                private void move(long steps)
                {
                    long position = getValue() == 0 ? 0 : getValue() - 1L;
                    position = Math.max(0, Math.min(Math.max(0, getMax() - 1L), position + steps));
                    setValue(position == 0 ? 0 : (int)position + 1);
                }
            }
        );
        playersAdvancingSpinner.setEditable(false);
        playersAdvancingSpinner.setDisable(true);
        playersAdvancingSpinner.getEditor().clear();
    }

    /**
     * This function updates the players advancing spinner when players are added or removed
     * It limits the value to the number of players and leaves the spinner empty if fewer than 2 players remain
     * @param playersAdvancingSpinner The players advancing spinner UI element
     * @param numPlayers The number of players in the tournament
     */
    public static void updatePlayersAdvancingSpinner(Spinner<Integer> playersAdvancingSpinner, int numPlayers)
    {
        SpinnerValueFactory.IntegerSpinnerValueFactory vf =
            (SpinnerValueFactory.IntegerSpinnerValueFactory) playersAdvancingSpinner.getValueFactory();
        playersAdvancingSpinner.setDisable(numPlayers < 2);
        vf.setMax(numPlayers);
        if(numPlayers < 2)
        {
            vf.setValue(0);
            playersAdvancingSpinner.getEditor().clear();
            return;
        }
        playersAdvancingSpinner.getEditor().setText(String.valueOf(vf.getValue()));
    }

    /**
     * This function configures the behaviour of the games each spinner
     * @param gamesEachSpinner       The games each spinner UI element
     */
    public static void configureGamesEachSpinner(Spinner<Integer> gamesEachSpinner)
    {
        SpinnerValueFactory.IntegerSpinnerValueFactory vf =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        0, Integer.MAX_VALUE, 0
                );

        gamesEachSpinner.setValueFactory(vf);
        gamesEachSpinner.setEditable(false);
        gamesEachSpinner.getEditor().clear();
        gamesEachSpinner.setDisable(true);
    }

    /**
     * This function creates a custom alert and applies the css styling for that alert
     * @param type The alert type
     * @param title The alert title
     * @param header The alert header text
     * @param content The alert content text
     * @return A new alert
     */
    public static Alert createBasicAlert(Alert.AlertType type, String title, String header, String content) 
    {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        DialogStyling.apply(alert);
        return alert;
    }

    /**
     * This function creates a custom decision alert and applies css styling to that alert
     * @param type The alert type
     * @param title The alert title
     * @param header The alert header text
     * @param content The alert content text
     * @return A new alert
     */
    public static Alert createDecisionAlert(Alert.AlertType type, String title, String header, String content)
    {
        Alert alert = createBasicAlert(type, title, header, content);
        ButtonType yesButton = new ButtonType("Yes", ButtonBar.ButtonData.YES);
        ButtonType noButton  = new ButtonType("No", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(yesButton, noButton);
        return alert;
    }

    /**
     * This function creates a custom clear or keep alert and applies css styling to that alert
     * @param type The alert type
     * @param title The alert title
     * @param header The alert header text
     * @param content The alert content text
     * @return A new alert
     */
    public static Alert createClearKeepAlert(Alert.AlertType type, String title, String header, String content)
    {
        Alert alert = createBasicAlert(type, title, header, content);
        ButtonType clearButton = new ButtonType("Clear", ButtonBar.ButtonData.YES);
        ButtonType keepButton  = new ButtonType("Keep", ButtonBar.ButtonData.NO);
        ButtonType cancelButton = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(clearButton, keepButton, cancelButton);
        return alert;
    }

    /**
     * This function creates the seed shuffle prompt for tournaments with no round robin
     * @return A styled alert offering Shuffle, Preserve, and Cancel
     */
    public static Alert createSeedShuffleAlert()
    {
        Alert alert = createBasicAlert(Alert.AlertType.CONFIRMATION, "Playoff Seeding", "Shuffle Player Rankings?",
            "You are playing a tournament with no round robin. Would you like to shuffle the player rankings so that the playoff bracket is seeded randomly?");
        ButtonType shuffleButton = new ButtonType("Shuffle", ButtonBar.ButtonData.YES);
        ButtonType preserveButton = new ButtonType("Preserve", ButtonBar.ButtonData.NO);
        ButtonType cancelButton = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(shuffleButton, preserveButton, cancelButton);
        return alert;
    }

    /**
     * This function configures the dynamic behaviour of the schedule list view as well as its off-click behaviour
     * @param scheduleListView The schedule list view
     * @param root The root node of the main-view
     * @param editScheduleToggle The toggle button to make the schedule editable
     */
    public static void configureScheduleListView(ListView<Game> scheduleListView, StackPane root, ToggleButton editScheduleToggle)
    {
        scheduleListView.setFixedCellSize(36);
        // Sets the default empty size to the height of 6 games plus the border buffer
        double defaultHeight = scheduleListView.getFixedCellSize() * MIN_GAME_ROWS + 4;
        scheduleListView.setMinHeight(defaultHeight);
        scheduleListView.setPrefHeight(defaultHeight);
        scheduleListView.setMaxHeight(Region.USE_PREF_SIZE);
        VBox.setVgrow(scheduleListView, Priority.NEVER);
        root.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene == null) return;
            root.setFocusTraversable(true);
            root.setPickOnBounds(true);
            scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                Node target = (Node) e.getTarget();
                if (isInside(target, scheduleListView)) return;
                if (isInsideAControl(target)) return;
                Platform.runLater(() -> {
                    scheduleListView.getSelectionModel().clearSelection();
                    root.requestFocus();
                });
            });
        });
        editScheduleToggle.selectedProperty().addListener((obs, was, is) -> 
        {
            scheduleListView.pseudoClassStateChanged(EDIT_MODE, is);
        });
    }

    /** Gives each side of the matchup the same width so VS stays in the centre. */
    public static GridPane createScheduleMatchup(Game game)
    {
        Label left = new Label(game.isPlayoff() ? game.getSlotA().getName() : game.getPlayerA().getName());
        Label right = new Label(game.isPlayoff() ? game.getSlotB().getName() : game.getPlayerB().getName());
        Label versus = new Label("VS");
        left.setAlignment(Pos.CENTER_RIGHT);
        right.setAlignment(Pos.CENTER_LEFT);
        versus.setAlignment(Pos.CENTER);
        versus.getStyleClass().add("schedule-versus");
        for(Label label : new Label[]{left, versus, right})
        {
            label.setMinWidth(0);
            label.setMaxWidth(Double.MAX_VALUE);
        }

        GridPane matchup = new GridPane();
        matchup.setAlignment(Pos.CENTER);
        matchup.getStyleClass().add("schedule-matchup");
        for(int width : new int[]{44, 12, 44})
        {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(width);
            matchup.getColumnConstraints().add(column);
        }
        matchup.addRow(0, left, versus, right);
        return matchup;
    }

    /**
    * This function checks whether a given node is the specified container or a descendant of it in the scene graph
    * @param node The node to test
    * @param container The node to test containment against
    * @return True if the node is inside the container, false otherwise
    */
    private static boolean isInside(Node node, Node container) 
    {
        while (node != null) 
        {
            if (node == container) return true;
            node = node.getParent();
        }
        return false;
    }

    /**
    * This function checks whether the given node is part of the hierarchy of a JavaFX control
    * @param node The node to test
    * @return True if the node is part of the hierarchy of a javafx controller, false otherwise
    */
    private static boolean isInsideAControl(Node node) 
    {
        while (node != null) 
        {
            if (node instanceof javafx.scene.control.Control) return true;
            node = node.getParent();
        }
        return false;
    }

    /**
     * Computes the schedule height for the current round and window, with a six-game minimum.
     * @param scheduleListView The schedule list view
     * @param rightVBox The right vertical box
     * @param rightTopVBox The top vertical box in the right vertical box
     * @param roundsPagination The rounds pagination
     * @param paginationVSpacer The spacer between the list view and the rounds pagination
     * @return The preferred height of the schedule list
     */
    public static double getPreferredScheduleHeight(ListView<Game> scheduleListView, VBox rightVBox, VBox rightTopVBox,
        Pagination roundsPagination, Region paginationVSpacer)
    {
        double availableHeight =
        rightVBox.getHeight()
        - rightTopVBox.getHeight()
        - paginationVSpacer.getHeight()
        - roundsPagination.getHeight()
        - rightVBox.getSpacing() * 2
        - 4;
        double contentHeight = scheduleListView.getFixedCellSize() * scheduleListView.getItems().size() + 4;
        return Math.max(scheduleListView.getMinHeight(), Math.min(contentHeight, availableHeight));
    }

    /** The gap left below the players table, matching the margin beside it. */
    private static final double TABLE_BOTTOM_MARGIN = 24;

    /**
     * This function is a wrapper function to resize the players table when a new shedule is made or the window size is changed
     * @param playersTableView The players table-view
     * @param leftVBox The left vertical box
     * @param leftTopVBox The top vertical box in the left vertical box
     */
    public static void resizePlayersTable(TableView<Player> playersTableView, VBox leftVBox, VBox leftTopVBox)
    {
        if (playersTableView.getItems().isEmpty())
            return;

        // Leaves the same margin below the table as beside it, so it never runs to the window's edge.
        double availableHeight =
                leftVBox.getHeight()
                - leftTopVBox.getHeight()
                - leftVBox.getSpacing()
                - TABLE_BOTTOM_MARGIN;

        resizePlayersTableToContent(playersTableView, availableHeight);
    }

    /**
     * Eases a table up to its new height after a row has been added, rather than jumping. The table takes its
     * new height at once, so it never needs a scrollbar on the way, and a mask grows down to uncover it.
     * Shrinking and window resizes still follow at once.
     * @param from How tall the table was before the row was added
     */
    public static void easeTableGrowth(TableView<?> table, double from)
    {
        double to = table.getPrefHeight();
        if(table.getScene() == null || !table.isVisible() || from <= 0 || to <= from + 0.5) return;
        Rectangle reveal = new Rectangle();
        reveal.widthProperty().bind(table.widthProperty());
        reveal.setHeight(from);
        table.setClip(reveal);
        // Quick enough that adding players in a row never feels held up.
        Timeline grow = new Timeline(new KeyFrame(Duration.millis(50),
            new KeyValue(reveal.heightProperty(), to, Interpolator.EASE_OUT)));
        grow.setOnFinished(event -> {
            if(table.getClip() == reveal) table.setClip(null);
        });
        grow.play();
    }

    /**
     * This function sets the height of the players table based on the content in the players table
     * @param playersTableView The players table-view
     * @param availableHeight The available height to expand into
     */
    public static void resizePlayersTableToContent(TableView<Player> playersTableView, double availableHeight)
    {
        int itemCount = playersTableView.getItems().size();
        double rowHeight = playersTableView.getFixedCellSize();
        if (rowHeight <= 0)
            return;
        double buffer = 4;
        double headerHeight = getPlayersTableHeaderHeight(playersTableView);
        double contentHeight = headerHeight + rowHeight * itemCount + buffer;
        double cappedHeight = Math.min(contentHeight, availableHeight);
        playersTableView.setPrefHeight(cappedHeight);
    }

    /**
     * Returns the height of the header area of the given table-view
     * @param playersTableView The players table-view
     * @return The height of the table's column header, or 0 if the header node cannot be found
     */
    private static double getPlayersTableHeaderHeight(TableView<Player> playersTableView)
    {
        Node header = playersTableView.lookup(".column-header-background");
        if (header == null)
            return 0;
        return header.getBoundsInLocal().getHeight();
    }

    /**
     * Configures the players table
     * Configures the dynamic colouring as well as the click-away commits feature
     * @param playersTableView The players table-view
     * @param removePlayerButton The remove player button
     * @param awardHeld True for a player whose new placement is waiting for its animation
     */
    public static void configurePlayersTable(TableView<Player> playersTableView, Button removePlayerButton,
        Predicate<Player> awardHeld)
    {
        playersTableView.setRowFactory(tv -> new TableRow<Player>() {
            /**
             * Updates the visual state of the table row when its associated item or empty state changes
             * @param player The player associated with this row
             * @param empty True if the row is empty, false if it is not empty
             */
            @Override
            protected void updateItem(Player player, boolean empty)
            {
                super.updateItem(player, empty);
                boolean held = !empty && player != null && awardHeld.test(player);
                boolean podium = !empty && player != null && !held && player.getPlacement() > 0;
                pseudoClassStateChanged(PODIUM_ROW, podium);
                if (empty || player == null)
                {
                    setBackground(null);
                    setOpacity(1.0);
                }
                else if(podium)
                {
                    // Awarded rows stay fully visible without replacing the player's original colour
                    setBackground(PODIUM_BACKGROUNDS[player.getPlacement()]);
                    setOpacity(1.0);
                }
                else
                {
                    boolean faded = player.isEliminated() && !held;
                    setBackground(faded
                        ? ELIMINATED_BACKGROUND : DynamicColouringUtilities.standingsBackground(player.getColour()));
                    setOpacity(faded ? 0.55 : 1.0);
                }
            }
        });
        final EventHandler<MouseEvent> clearOnOutsideClick = e -> {
            Object target = e.getTarget();
            if (!(target instanceof Node node))
            {
                playersTableView.getSelectionModel().clearSelection();
                return;
            }

            // Skip deselect if clicking the Remove button
            if (removePlayerButton != null && isInNode(node, removePlayerButton))
            {
                return;
            }

            // Skip deselect if clicking inside the table
            if (isInNode(node, playersTableView))
            {
                return;
            }

            // Otherwise: clicked outside
            playersTableView.getSelectionModel().clearSelection();
        };

        playersTableView.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null)
            {
                oldScene.removeEventFilter(MouseEvent.MOUSE_PRESSED, clearOnOutsideClick);
            }
            if (newScene != null)
            {
                newScene.addEventFilter(MouseEvent.MOUSE_PRESSED, clearOnOutsideClick);
            }
        });

        if (playersTableView.getScene() != null)
        {
            playersTableView.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, clearOnOutsideClick);
        }
    }

    /**
     * Configures the name column
     * Configures editing of a player's name
     * @param nameColumn The name column in the players table
     * @param awardHeld True for a player whose trophy is waiting for its animation
     */
    public static void configureNameColumn(TableColumn<Player, String> nameColumn, Predicate<Player> awardHeld)
    {
        nameColumn.setCellFactory(col ->
            new TextFieldTableCell<Player, String>(new DefaultStringConverter())
            {
                private TextField textField;
                private Node trophy;
                private int trophyPlacement;
                private final javafx.beans.value.ChangeListener<Boolean> focusListener =
                    (obs, had, has) -> {
                        if (!has && isEditing() && textField != null) {
                            commitEdit(textField.getText());
                        }
                    };
                /**
                 * Updates the name and its trophy while resetting graphics on recycled cells
                 * @param name The player's name
                 * @param empty True if this cell has no player
                 */
                @Override
                public void updateItem(String name, boolean empty)
                {
                    super.updateItem(name, empty);
                    updateTrophy();
                }

                /**
                 * Shows an award beside the name without interfering with the name editor
                 */
                private void updateTrophy()
                {
                    if(isEditing())
                        return;
                    Player player = getTableRow() == null ? null : getTableRow().getItem();
                    int placement = isEmpty() || player == null || awardHeld.test(player) ? 0 : player.getPlacement();
                    if(placement == 0)
                    {
                        trophy = null;
                        trophyPlacement = 0;
                        setGraphic(null);
                        return;
                    }
                    if(trophy == null || trophyPlacement != placement)
                    {
                        trophy = TrophyUtilities.createTrophy(placement);
                        trophyPlacement = placement;
                    }
                    setGraphicTextGap(7);
                    setGraphic(trophy);
                }

                /**
                 * Restores the trophy after a name change is committed
                 * @param name The new player name
                 */
                @Override
                public void commitEdit(String name)
                {
                    super.commitEdit(name);
                    updateTrophy();
                }
                /**
                 * Initializes editing for the cell and attaches a focus listener to the underlying text field when editing begins
                 */
                @Override
                public void startEdit()
                {
                    super.startEdit();

                    if (getGraphic() instanceof TextField tf)
                    {
                        textField = tf;
                        textField.focusedProperty().removeListener(focusListener);
                        textField.focusedProperty().addListener(focusListener);
                    }
                }
                /**
                 * Cancels editing for the cell and removes the focus listener from the text field
                 */
                @Override
                public void cancelEdit()
                {
                    super.cancelEdit();
                    if (textField != null) 
                    {
                        textField.focusedProperty().removeListener(focusListener);
                    }
                    updateTrophy();
                }
            }
        );
    }

    /**
     * Determines whether the given target node is contained within the specified container node
     * @param target The node to test for containment
     * @param container The node to test against as a potential ancestor
     * @return True if the container is an ancestor of the target (or the same node), false otherwise
     */
    private static boolean isInNode(Node target, Node container)
    {
        for (Node n = target; n != null; n = n.getParent())
        {
            if (n == container) return true;
        }
        return false;
    }

    /**
     * Configures all table columns
     * Particularily the refresh feature of all the columns
     * @param nameColumn The name column
     * @param winsColumn The wins column
     * @param playedColumn The played column
     * @param ratioColumn The ratio column
     */
    public static void configureAllTableColumns(
        TableColumn<Player, String> nameColumn,
        TableColumn<Player, Integer> winsColumn,
        TableColumn<Player, Integer> playedColumn,
        TableColumn<Player, Double> ratioColumn)
    {
        // Marks only the statistical columns for fading during playoffs
        winsColumn.getStyleClass().add("stats-column");
        playedColumn.getStyleClass().add("stats-column");
        ratioColumn.getStyleClass().add("stats-column");
        nameColumn.setCellValueFactory(cellData ->
            new ReadOnlyObjectWrapper<>(cellData.getValue().getName())
        );   
        winsColumn.setCellValueFactory(cellData ->
            new ReadOnlyObjectWrapper<>(cellData.getValue().getWins())
        ); 
        playedColumn.setCellValueFactory(cellData ->
            new ReadOnlyObjectWrapper<>(cellData.getValue().getGamesPlayed())
        ); 
        ratioColumn.setCellValueFactory(cellData ->
            new ReadOnlyObjectWrapper<>(cellData.getValue().getRatio())
        ); 
    }

    /** A dark metallic surface with light concentrated around the trophy and the leading edge. */
    private static Background createMedalBackground(String highlight, String reflectedLight, String shadow)
    {
        return DynamicColouringUtilities.standingsBackground(Color.web(highlight), Color.web(reflectedLight),
            Color.web(shadow), 0.13);
    }
}
