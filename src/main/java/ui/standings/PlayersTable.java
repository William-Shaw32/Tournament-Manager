package ui.standings;

import java.util.function.Predicate;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.Background;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import javafx.util.converter.DefaultStringConverter;
import model.Player;
import ui.style.PlayerBackgrounds;
import ui.style.Trophies;

/** How the players table draws its rows and names, and how tall it is. */
final class PlayersTable
{
    private static final PseudoClass PODIUM_ROW = PseudoClass.getPseudoClass("podium");
    private static final double ELIMINATED_OPACITY = 0.55;
    private static final Background ELIMINATED_BACKGROUND =
        PlayerBackgrounds.standingsBackground(Color.web("#52606b"));
    /** By placement, with nothing at 0. */
    private static final Background[] PODIUM_BACKGROUNDS = {
        null,
        medalBackground("#ffe173", "#bca03d", "#30213d"),
        medalBackground("#bceeff", "#4987b8", "#252741"),
        medalBackground("#ffb785", "#b5634e", "#392138")
    };

    private PlayersTable() {}

    /**
     * Draws each row in its player's colour, a medal's, or grey once they are eliminated
     * @param awardHeld True for a player whose new standing is waiting for its animation
     */
    static void installRows(TableView<Player> table, Predicate<Player> awardHeld)
    {
        table.setRowFactory(view -> new TableRow<>()
        {
            @Override protected void updateItem(Player player, boolean empty)
            {
                super.updateItem(player, empty);
                boolean shown = !empty && player != null;
                boolean held = shown && awardHeld.test(player);
                boolean podium = shown && !held && player.getPlacement() > 0;
                boolean faded = shown && !held && !podium && player.isEliminated();
                pseudoClassStateChanged(PODIUM_ROW, podium);
                // Awarded rows stay fully visible without replacing the player's original colour.
                setBackground(!shown ? null : podium ? PODIUM_BACKGROUNDS[player.getPlacement()]
                    : faded ? ELIMINATED_BACKGROUND : PlayerBackgrounds.standingsBackground(player.getColour()));
                setOpacity(faded ? ELIMINATED_OPACITY : 1);
            }
        });
    }

    /** Reads each column from the player, and marks the statistics so they can fade during the playoffs. */
    static void installValues(TableColumn<Player, String> name, TableColumn<Player, Integer> wins,
        TableColumn<Player, Integer> played, TableColumn<Player, Double> ratio)
    {
        name.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getName()));
        wins.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getWins()));
        played.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getGamesPlayed()));
        ratio.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRatio()));
        wins.getStyleClass().add("stats-column");
        played.getStyleClass().add("stats-column");
        ratio.getStyleClass().add("stats-column");
    }

    /** Lets names be edited in place, with any trophy beside them. */
    static void installNames(TableColumn<Player, String> column, Predicate<Player> awardHeld)
    {
        column.setCellFactory(view -> new NameCell(awardHeld));
    }

    /** Fits the table to its rows, up to the room there is for it. */
    static void fit(TableView<Player> table, double availableHeight)
    {
        if(table.getItems().isEmpty() || table.getFixedCellSize() <= 0) return;
        Node header = table.lookup(".column-header-background");
        double headerHeight = header == null ? 0 : header.getBoundsInLocal().getHeight();
        // A pixel over the borders, which some display scales round up, or a scroll bar would appear for it.
        double borders = 5;
        double contentHeight = headerHeight + table.getFixedCellSize() * table.getItems().size() + borders;
        table.setPrefHeight(Math.min(contentHeight, availableHeight));
    }

    /**
     * Eases a table up to its new height after a row has been added, rather than jumping. The table takes its
     * new height at once, so it never needs a scrollbar on the way, and a mask grows down to uncover it.
     * Shrinking and window resizes still follow at once.
     * @param from How tall the table was before the row was added
     */
    static void easeGrowth(TableView<?> table, double from)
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

    /** A dark metallic surface with light concentrated around the trophy and the leading edge. */
    private static Background medalBackground(String highlight, String reflectedLight, String shadow)
    {
        return PlayerBackgrounds.standingsBackground(Color.web(highlight), Color.web(reflectedLight),
            Color.web(shadow), 0.13);
    }

    /** A name that saves when its editor loses focus, and a trophy that steps aside while it is edited. */
    private static final class NameCell extends TextFieldTableCell<Player, String>
    {
        private final Predicate<Player> awardHeld;
        private TextField editor;
        private Node trophy;
        private int trophyPlacement;
        private final ChangeListener<Boolean> editorFocus = (property, had, has) -> {
            if(!has && isEditing() && editor != null) commitEdit(editor.getText());
        };

        NameCell(Predicate<Player> awardHeld)
        {
            super(new DefaultStringConverter());
            this.awardHeld = awardHeld;
        }

        @Override public void updateItem(String name, boolean empty)
        {
            super.updateItem(name, empty);
            updateTrophy();
        }

        @Override public void startEdit()
        {
            super.startEdit();
            if(getGraphic() instanceof TextField field)
            {
                editor = field;
                editor.focusedProperty().removeListener(editorFocus);
                editor.focusedProperty().addListener(editorFocus);
            }
        }

        @Override public void commitEdit(String name)
        {
            super.commitEdit(name);
            updateTrophy();
        }

        @Override public void cancelEdit()
        {
            super.cancelEdit();
            if(editor != null) editor.focusedProperty().removeListener(editorFocus);
            updateTrophy();
        }

        /** Shows the trophy a player has earned, unless their name is being edited or the award is still to come. */
        private void updateTrophy()
        {
            if(isEditing()) return;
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
                trophy = Trophies.createTrophy(placement);
                trophyPlacement = placement;
            }
            setGraphicTextGap(5);
            setGraphic(trophy);
        }
    }
}
