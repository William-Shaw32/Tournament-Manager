package controllers;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import data_classes.Game;
import data_classes.Player;
import data_classes.Schedule;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.VLineTo;

/**
 * This class displays the existing playoff games in a separate read-only window
 * It follows winner connections rather than the editable schedule order
 * @author William Shaw
 */
public class BracketController
{
    public static final int MAX_PLAYERS = 32;
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass WINNER = PseudoClass.getPseudoClass("winner");

    @FXML private ScrollPane bracketScrollPane;
    @FXML private Pane bracketPane;
    @FXML private Label bracketStatusLabel;

    private ArrayList<Schedule.Round> rounds = new ArrayList<>();
    private Game currentGame;
    private int numPlayers;

    /**
     * This function redraws the bracket when the available window space changes
     */
    @FXML
    private void initialize()
    {
        bracketScrollPane.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) -> drawBracket());
    }

    /**
     * This function refreshes the bracket from the same games used by the main schedule
     * @param schedule The current tournament schedule
     * @param currentGame The game currently shown on the scoreboard
     */
    public void refreshBracket(Schedule schedule, Game currentGame)
    {
        rounds = schedule.getPlayoffRounds();
        numPlayers = schedule.getPlayoffPlayerCount();
        this.currentGame = currentGame;
        if(numPlayers == 0)
            bracketStatusLabel.setText("No playoff bracket");
        else if(numPlayers > MAX_PLAYERS)
            bracketStatusLabel.setText("Bracket view is available for up to " + MAX_PLAYERS + " players");
        else
        {
            Game finalGame = rounds.get(rounds.size() - 1).getGames().get(0);
            Player champion = finalGame.getWinner();
            bracketStatusLabel.setText(champion == null ? numPlayers + " players" : "Champion: " + champion.getName());
        }
        drawBracket();
    }

    /**
     * This function lays out actual matches without drawing empty bye games
     * It reduces card sizes for larger brackets and preserves readable minimum sizes when the window is small
     */
    private void drawBracket()
    {
        bracketPane.getChildren().clear();
        if(numPlayers < 2 || numPlayers > MAX_PLAYERS)
        {
            bracketPane.setMinSize(0, 0);
            bracketPane.setPrefSize(0, 0);
            return;
        }
        Bounds viewport = bracketScrollPane.getViewportBounds();
        if(viewport.getWidth() <= 0 || viewport.getHeight() <= 0)
            return;

        int numRounds = rounds.size();
        int openingPositions = 1 << (numRounds - 1);
        double padding = 22;
        double headingHeight = 38;
        double gap = clamp(viewport.getWidth() * 0.035, 28, 64);
        double minWidth = padding * 2 + numRounds * 148 + (numRounds - 1) * gap;
        double minHeight = padding * 2 + headingHeight + openingPositions * 44;
        double width = Math.max(viewport.getWidth(), minWidth);
        double height = Math.max(viewport.getHeight(), minHeight);
        double cardWidth = Math.min(240, (width - padding * 2 - gap * (numRounds - 1)) / numRounds);
        double diagramWidth = cardWidth * numRounds + gap * (numRounds - 1);
        double left = (width - diagramWidth) / 2;
        double plotTop = padding + headingHeight;
        double plotHeight = height - plotTop - padding;
        double pitch = plotHeight / openingPositions;
        double cardHeight = clamp(pitch - 6, 38, 78);
        double fontSize = clamp((cardHeight - 5) / 3.5, 12, 19);

        bracketPane.setMinSize(minWidth, minHeight);
        bracketPane.setPrefSize(width, height);
        Map<Game, Point2D> positions = new IdentityHashMap<>();
        Game finalGame = rounds.get(numRounds - 1).getGames().get(0);
        positionGame(finalGame, numRounds - 1, plotTop, plotHeight, left, cardWidth + gap, positions);

        // Draws right-angle connections behind the match cards
        for(Map.Entry<Game, Point2D> entry : positions.entrySet())
        {
            Game game = entry.getKey();
            Point2D position = entry.getValue();
            double offset = (cardHeight - 5) / 4;
            drawConnection(game.getSlotA(), position, -offset, cardWidth, positions);
            drawConnection(game.getSlotB(), position, offset, cardWidth, positions);
        }
        for(int i = 0; i < numRounds; i++)
        {
            Label title = new Label(rounds.get(i).getName());
            title.getStyleClass().add("bracket-round-title");
            title.setStyle("-fx-font-size: " + clamp(cardWidth / 12, 12, 18) + "px;");
            title.setManaged(false);
            title.setMouseTransparent(true);
            title.resizeRelocate(left + i * (cardWidth + gap), padding, cardWidth, 28);
            bracketPane.getChildren().add(title);
        }
        for(Map.Entry<Game, Point2D> entry : positions.entrySet())
        {
            Game game = entry.getKey();
            Point2D position = entry.getValue();
            VBox card = new VBox();
            card.setUserData(game);
            card.getStyleClass().add("bracket-match");
            card.pseudoClassStateChanged(CURRENT, game == currentGame && !game.getPlayed());
            card.setManaged(false);
            card.setMouseTransparent(true);
            card.getChildren().addAll(createPlayerLabel(game, game.getSlotA(), cardHeight, fontSize),
                createPlayerLabel(game, game.getSlotB(), cardHeight, fontSize));
            card.resizeRelocate(position.getX(), position.getY() - cardHeight / 2, cardWidth, cardHeight);
            bracketPane.getChildren().add(card);
        }
    }

    /**
     * This function recursively places each game in its original bracket position
     * A seeded bye starts directly in its later match without creating an earlier card
     * @param game The game being positioned
     * @param roundIndex The original elimination round
     * @param top The top of the subtree's available area
     * @param span The height assigned to this subtree
     * @param left The leftmost bracket column
     * @param columnWidth The distance between consecutive columns
     * @param positions The resulting positions keyed by game identity
     */
    private void positionGame(Game game, int roundIndex, double top, double span,
        double left, double columnWidth, Map<Game, Point2D> positions)
    {
        positions.put(game, new Point2D(left + roundIndex * columnWidth, top + span / 2));
        Game first = game.getSlotA().getSourceGame();
        Game second = game.getSlotB().getSourceGame();
        if(first != null)
            positionGame(first, roundIndex - 1, top, span / 2, left, columnWidth, positions);
        if(second != null)
            positionGame(second, roundIndex - 1, top + span / 2, span / 2, left, columnWidth, positions);
    }

    /**
     * This function connects an earlier match to the correct player slot using horizontal and vertical segments
     * @param slot The destination slot
     * @param destination The center of the destination match
     * @param offset The vertical offset of this player slot
     * @param cardWidth The match card width
     * @param positions The original bracket positions
     */
    private void drawConnection(Game.Slot slot, Point2D destination, double offset,
        double cardWidth, Map<Game, Point2D> positions)
    {
        Game source = slot.getSourceGame();
        if(source == null)
            return;
        Point2D start = positions.get(source);
        double startX = start.getX() + cardWidth;
        double middleX = (startX + destination.getX()) / 2;
        Path connection = new Path(new MoveTo(startX, start.getY()), new HLineTo(middleX),
            new VLineTo(destination.getY() + offset), new HLineTo(destination.getX()));
        connection.getStyleClass().add("bracket-connection");
        connection.setManaged(false);
        connection.setMouseTransparent(true);
        bracketPane.getChildren().add(connection);
    }

    /**
     * This function creates a coloured player rectangle or a generic seed or TBD rectangle
     * @param game The match containing this player
     * @param slot The player position
     * @param cardHeight The combined height of both player rows
     * @param fontSize The readable font size for this bracket density
     * @return The read-only player label
     */
    private Label createPlayerLabel(Game game, Game.Slot slot, double cardHeight, double fontSize)
    {
        Player player = slot.getPlayer();
        Label label = new Label(slot.getName());
        label.getStyleClass().add("bracket-player");
        label.setStyle("-fx-font-size: " + fontSize + "px;");
        label.setMinHeight((cardHeight - 7) / 2);
        label.setPrefHeight((cardHeight - 7) / 2);
        label.setMaxHeight(Region.USE_PREF_SIZE);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setBackground(new Background(new BackgroundFill(
            player == null ? Color.web("#243847") : player.getColour(), new CornerRadii(4), Insets.EMPTY)));
        label.pseudoClassStateChanged(WINNER, player != null && game.getWinner() == player);
        return label;
    }

    /**
     * Keeps a layout value between its readable minimum and preferred maximum
     * @param value The proposed value
     * @param minimum The minimum value
     * @param maximum The maximum value
     * @return The constrained value
     */
    private double clamp(double value, double minimum, double maximum)
    {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
