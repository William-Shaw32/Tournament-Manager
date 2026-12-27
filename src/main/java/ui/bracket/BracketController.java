package ui.bracket;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import model.Game;
import model.Player;
import model.Schedule;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BorderPane;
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
import javafx.util.Duration;
import ui.style.DynamicColouringUtilities;
import ui.main.MainControllerUtilities;
import ui.motion.ScrollBarFade;
import ui.motion.TextMotion;

/**
 * This class displays the existing playoff games in a separate read-only window
 * It follows winner connections rather than the editable schedule order
 * @author William Shaw
 */
public class BracketController
{
    public static final int MAX_PLAYERS = 32;
    /** Said while a bracket is too large to show, until enough players have been knocked out. */
    public static final String LIMIT_MESSAGE = "Bracket view opens once " + MAX_PLAYERS + " players remain";
    private static final double MIN_CARD_WIDTH = 148;
    private static final double MIN_CARD_HEIGHT = 38;
    private static final double MIN_MATCH_GAP = 6;
    /** A new shape fades the old bracket out completely before the new one fades in. */
    private static final Duration FADE_OUT = Duration.millis(200);
    private static final Duration FADE_IN = Duration.millis(300);
    private static final Background PLACEHOLDER_BACKGROUND = new Background(
        new BackgroundFill(Color.web("#243847"), new CornerRadii(4), Insets.EMPTY));

    @FXML private BorderPane bracketRoot;
    @FXML private ScrollPane bracketScrollPane;
    @FXML private Pane bracketPane;
    @FXML private VBox bracketHeader;
    @FXML private Label bracketStatusLabel;

    private BracketGames games;
    private boolean showable;
    private TextMotion textMotion;
    private BracketAdvance advance;
    /** The shape last shown, and the fade between shapes while it plays. */
    private String shownShape;
    private Timeline reshape;
    private boolean fadingOut;
    private Schedule pending;
    private int numPlayers;

    /**
     * The playoff games the bracket shows. A bracket larger than {@link #MAX_PLAYERS} leaves out its opening
     * rounds, so it looks as though it began with only the players still in it.
     */
    private record BracketGames(List<Schedule.Round> rounds, Game championship, Game thirdPlace)
    {
        private BracketGames(Schedule schedule)
        {
            this(shownRounds(schedule), schedule.getChampionshipGame(), schedule.getThirdPlaceGame());
        }

        private static List<Schedule.Round> shownRounds(Schedule schedule)
        {
            List<Schedule.Round> rounds = schedule.getPlayoffRounds();
            return rounds.subList(schedule.firstShownPlayoffRound(MAX_PLAYERS), rounds.size());
        }
    }

    /**
     * Whether the bracket can be shown: it has playoffs, and either every round fits or the opening rounds
     * that do not fit have all been played, leaving at most {@link #MAX_PLAYERS} players in it
     */
    public static boolean isShowable(Schedule schedule)
    {
        if(schedule.getPlayoffPlayerCount() < 2) return false;
        int firstShown = schedule.firstShownPlayoffRound(MAX_PLAYERS);
        return firstShown == 0 || schedule.playoffRoundsPlayedBefore(firstShown);
    }

    /** The playoff rounds shown, as a number of rounds, for sizing a view of the bracket. */
    public static int shownRoundCount(Schedule schedule)
    {
        return schedule.getPlayoffRounds().size() - schedule.firstShownPlayoffRound(MAX_PLAYERS);
    }

    public record RevealSlot(int order, Player player, Label label) { }

    public record RevealDiagram(Pane pane, List<RevealSlot> slots) { }

    /**
     * Which slots a round animation fills, and in what order
     * @param completedGames The round just finished, or none for the opening seed reveal
     * @param openingGames When a large bracket first becomes small enough to show, its first shown round,
     *     whose players are all placed in seed order as though the bracket began there
     * @param slots Collects the slots the animation will fill
     */
    private record RoundReveal(List<Game> completedGames, List<Game> openingGames, List<RevealSlot> slots)
    {
        int order(Game game, Game.Slot slot, Player player)
        {
            if(player == null) return 0;
            if(completedGames.isEmpty()) return slot.getSeed();
            if(openingGames.contains(game)) return Math.max(1, originalSeed(slot));
            Game source = slot.getSourceGame();
            int sourceIndex = source == null ? -1 : completedGames.indexOf(source);
            if(sourceIndex < 0) return 0;
            // Fill the final first, followed by the semifinal losers' third-place matchup.
            return sourceIndex + 1 + (game.isThirdPlace() ? completedGames.size() : 0);
        }
    }

    /**
     * The seed a player in this slot began the playoffs with, following them back through the games they won
     * @return The seed, or 0 when the slot is still waiting for its player
     */
    private static int originalSeed(Game.Slot slot)
    {
        if(slot.getSeed() > 0) return slot.getSeed();
        Game source = slot.getSourceGame();
        Player player = slot.getPlayer();
        if(source == null || player == null) return 0;
        if(source.getSlotA().getPlayer() == player) return originalSeed(source.getSlotA());
        if(source.getSlotB().getPlayer() == player) return originalSeed(source.getSlotB());
        return 0;
    }

    /** Leaves only the slots needed for the current reveal empty. */
    public static RevealDiagram createRevealDiagram(Schedule schedule, List<Game> completedGames, double width, double height)
    {
        Pane pane = new Pane();
        pane.getStyleClass().add("bracket-diagram");
        List<RevealSlot> slots = new ArrayList<>();
        BracketGames games = new BracketGames(schedule);
        // The round that leaves a large bracket small enough to show places everyone, byes included.
        int firstShown = schedule.firstShownPlayoffRound(MAX_PLAYERS);
        List<Game> openingGames = firstShown > 0 && !completedGames.isEmpty()
            && schedule.getPlayoffRounds().get(firstShown - 1).getGames().contains(completedGames.get(0))
            ? games.rounds().get(0).getGames() : List.of();
        if(games.championship() != null)
            drawDiagram(pane, games, width, height, new RoundReveal(completedGames, openingGames, slots));
        slots.sort(Comparator.comparingInt(RevealSlot::order));
        return new RevealDiagram(pane, List.copyOf(slots));
    }

    /**
     * This function redraws the bracket when the available window space changes
     */
    @FXML
    private void initialize()
    {
        bracketHeader.getChildren().addFirst(MainControllerUtilities.createViewerHeading("Playoffs"));
        textMotion = new TextMotion(bracketRoot);
        ScrollBarFade.install(bracketScrollPane);
        advance = new BracketAdvance(bracketPane, label -> label.getBackground() == PLACEHOLDER_BACKGROUND, PLACEHOLDER_BACKGROUND);
        bracketScrollPane.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) -> {
            // Resizing moves every card, so any slot still loading simply shows its player.
            if(oldBounds == null || oldBounds.getWidth() != newBounds.getWidth() || oldBounds.getHeight() != newBounds.getHeight())
                advance.finish();
            drawBracket();
        });
    }

    /**
     * This function refreshes the bracket from the same games used by the main schedule
     * @param schedule The current tournament schedule
     */
    public void refreshBracket(Schedule schedule)
    {
        String shape = shapeOf(schedule);
        boolean reshaped = shownShape != null && !shape.equals(shownShape);
        shownShape = shape;
        if(reshape != null)
        {
            // Mid fade, the newest schedule is the one shown once the old bracket has gone.
            pending = schedule;
            if(!fadingOut) show(schedule);
            return;
        }
        if(reshaped && bracketPane.getScene() != null && bracketPane.getScene().getWindow() != null
            && bracketPane.getScene().getWindow().isShowing())
        {
            fadeOutThenIn(schedule);
            return;
        }
        show(schedule);
    }

    /**
     * The bracket's shape: how many advance, the rounds and their games, and whether there is a
     * third place game. Results filling in do not change it.
     */
    private static String shapeOf(Schedule schedule)
    {
        StringBuilder shape = new StringBuilder().append(schedule.getPlayoffPlayerCount())
            .append(isShowable(schedule) ? ":from" + schedule.firstShownPlayoffRound(MAX_PLAYERS) : ":hidden");
        for(Schedule.Round round : schedule.getPlayoffRounds()) shape.append(':').append(round.getGames().size());
        return shape.append(schedule.getThirdPlaceGame() == null ? "" : ":bronze").toString();
    }

    /**
     * Fades the whole bracket out, redraws it in its new shape, then fades it back in. A bracket that
     * has gone entirely just fades out, leaving its status message to fade in.
     */
    private void fadeOutThenIn(Schedule schedule)
    {
        pending = schedule;
        fadingOut = true;
        reshape = new Timeline(new KeyFrame(FADE_OUT,
            new KeyValue(bracketPane.opacityProperty(), 0, Interpolator.EASE_IN),
            new KeyValue(bracketStatusLabel.opacityProperty(), 0, Interpolator.EASE_IN)));
        reshape.setOnFinished(event -> {
            fadingOut = false;
            show(pending);
            reshape = new Timeline(new KeyFrame(FADE_IN,
                new KeyValue(bracketPane.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(bracketStatusLabel.opacityProperty(), 1, Interpolator.EASE_OUT)));
            reshape.setOnFinished(done -> {
                reshape = null;
                pending = null;
            });
            reshape.play();
        });
        reshape.play();
    }

    /** Draws the bracket for this schedule straight away. */
    private void show(Schedule schedule)
    {
        // A change of shape fades the whole bracket rather than loading single slots.
        if(reshape != null) advance.finish();
        games = new BracketGames(schedule);
        numPlayers = schedule.getPlayoffPlayerCount();
        showable = isShowable(schedule);
        if(numPlayers == 0)
            bracketStatusLabel.setText("No playoff bracket");
        else if(!showable)
            bracketStatusLabel.setText(LIMIT_MESSAGE);
        else
        {
            Player champion = games.championship().getWinner();
            bracketStatusLabel.setText(champion == null ? "" : "Champion: " + champion.getName());
        }
        boolean appearing = !bracketStatusLabel.isVisible() && !bracketStatusLabel.getText().isEmpty();
        bracketStatusLabel.setVisible(!bracketStatusLabel.getText().isEmpty());
        bracketStatusLabel.setManaged(bracketStatusLabel.isVisible());
        // The champion line fades in when the final ends. A change of shape already fades it with the bracket.
        if(appearing && reshape == null && bracketStatusLabel.getScene() != null)
            textMotion.fadeIn(bracketStatusLabel);
        drawBracket();
    }

    /** Whether players are still loading into their slots, which the round animation waits for. */
    public boolean isAdvancing()
    {
        return advance.isPlaying();
    }

    /** The colour of the player shown in a slot. */
    private static Color colourInSlot(Label label)
    {
        if(!(label.getParent() instanceof VBox card) || !(card.getUserData() instanceof Game game)) return null;
        Game.Slot slot = card.getChildren().indexOf(label) == 0 ? game.getSlotA() : game.getSlotB();
        return slot.getPlayer() == null ? null : slot.getPlayer().getColour();
    }

    /**
     * Crossfades a renamed player's name in the bracket, the same way the schedule does.
     * Call it once the bracket has been refreshed with the new name.
     */
    public void renamed(String before, String after)
    {
        textMotion.fadeText(bracketPane, before, after);
    }

    /**
     * This function lays out actual matches without drawing empty bye games
     * It reduces card sizes for larger brackets and preserves readable minimum sizes when the window is small
     */
    private void drawBracket()
    {
        bracketPane.getChildren().clear();
        if(numPlayers < 2 || !showable)
        {
            bracketPane.setMinSize(0, 0);
            bracketPane.setPrefSize(0, 0);
            advance.finish();
            advance.forget();
            return;
        }
        Bounds viewport = bracketScrollPane.getViewportBounds();
        if(viewport.getWidth() <= 0 || viewport.getHeight() <= 0)
            return;
        drawDiagram(bracketPane, games, viewport.getWidth(), viewport.getHeight(), null);
        // Every redraw reads the live games, so whichever one shows a player who has just advanced loads them in.
        advance.redrawn(BracketController::colourInSlot, reshape == null);
    }

    private static void drawDiagram(Pane bracketPane, BracketGames games, double viewportWidth,
        double viewportHeight, RoundReveal reveal)
    {
        List<Schedule.Round> rounds = games.rounds();
        Game thirdPlace = games.thirdPlace();
        int numRounds = rounds.size();
        int openingPositions = 1 << (numRounds - 1);
        // Grows the cards and text with the window instead of only stretching the connections
        double scale = clamp(Math.min(viewportWidth / 1100, viewportHeight / 600), 1, 2);
        boolean denseBracket = openingPositions >= MAX_PLAYERS / 2;
        double horizontalPadding = 22 * scale;
        double verticalPadding = (denseBracket ? 14 : 22) * scale;
        double headingHeight = (denseBracket ? 46 : 54) * scale;
        double gap = clamp(viewportWidth * 0.045, 28, 110);
        double minWidth = horizontalPadding * 2 + numRounds * MIN_CARD_WIDTH + (numRounds - 1) * gap;
        double minTreeHeight = openingPositions * (MIN_CARD_HEIGHT + MIN_MATCH_GAP);
        double bronzeHeadingSpace = 60 * scale;
        double minPlotHeight = minTreeHeight;
        if(thirdPlace != null)
            minPlotHeight = Math.max(minPlotHeight, bronzeHeadingSpace + (minTreeHeight + 3 * MIN_CARD_HEIGHT) / 2);
        double minHeight = verticalPadding * 2 + headingHeight + minPlotHeight;
        double width = Math.max(viewportWidth, minWidth);
        double height = Math.max(viewportHeight, minHeight);
        double plotTop = verticalPadding + headingHeight;
        double plotHeight = height - plotTop - verticalPadding;
        double cardHeight = clamp(plotHeight / openingPositions - MIN_MATCH_GAP, MIN_CARD_HEIGHT, 94 * scale);
        double treeHeight = plotHeight;
        if(thirdPlace != null)
        {
            // Raise the championship tree when the final needs clearance above the third-place heading.
            double availableForTreeAndBronze = 2 * (plotHeight - bronzeHeadingSpace);
            double maxCardHeight = (availableForTreeAndBronze - openingPositions * MIN_MATCH_GAP) / (openingPositions + 3);
            cardHeight = Math.min(cardHeight, maxCardHeight);
            treeHeight = Math.min(plotHeight, availableForTreeAndBronze - 3 * cardHeight);
        }
        // Center the columns and cap their proportions while preserving room for names in dense brackets.
        double availableCardWidth = (width - horizontalPadding * 2 - gap * (numRounds - 1)) / numRounds;
        double cardWidth = Math.min(availableCardWidth, Math.max(MIN_CARD_WIDTH, cardHeight * 3));
        double diagramWidth = cardWidth * numRounds + gap * (numRounds - 1);
        double left = (width - diagramWidth) / 2;
        double headingSideSpace = Math.min(gap / 2, left);
        double fontSize = clamp((cardHeight - 5) / 3.5, 12, 17 * scale);
        // Keeps the round headings prominent above the names at every bracket density
        double titleSize = Math.max(18, fontSize * 1.4);

        bracketPane.setMinSize(minWidth, minHeight);
        bracketPane.setPrefSize(width, height);
        Map<Game, Point2D> positions = new IdentityHashMap<>();
        Game finalGame = games.championship();
        positionGame(finalGame, numRounds - 1, plotTop, treeHeight, left, cardWidth + gap, positions);

        // Draws right-angle connections behind the match cards
        for(Map.Entry<Game, Point2D> entry : positions.entrySet())
        {
            Game game = entry.getKey();
            Point2D position = entry.getValue();
            double offset = (cardHeight - 5) / 4;
            drawConnection(bracketPane, game.getSlotA(), position, -offset, cardWidth, positions);
            drawConnection(bracketPane, game.getSlotB(), position, offset, cardWidth, positions);
        }
        for(int i = 0; i < numRounds; i++)
        {
            Label title = new Label(rounds.get(i).getName());
            title.getStyleClass().add("bracket-round-title");
            title.setStyle("-fx-font-size: " + titleSize + "px;");
            title.setManaged(false);
            title.setMouseTransparent(true);
            title.setWrapText(true);
            title.resizeRelocate(left + i * (cardWidth + gap) - headingSideSpace, verticalPadding,
                cardWidth + 2 * headingSideSpace, 44 * scale);
            bracketPane.getChildren().add(title);
        }
        for(Map.Entry<Game, Point2D> entry : positions.entrySet())
        {
            addMatchCard(bracketPane, entry.getKey(), entry.getValue(), cardWidth, cardHeight, fontSize, reveal);
        }
        if(thirdPlace != null)
        {
            Point2D finalPosition = positions.get(finalGame);
            // Keeps the bronze match in the bottom corner, separate from the championship tree
            double bronzeTop = height - verticalPadding - cardHeight;
            double bronzeTitleHeight = titleSize * 1.5;
            Label title = new Label("3rd Place");
            title.getStyleClass().add("bracket-round-title");
            title.setStyle("-fx-font-size: " + titleSize + "px;");
            title.setManaged(false);
            title.setMouseTransparent(true);
            title.resizeRelocate(finalPosition.getX(), bronzeTop - bronzeTitleHeight - 10 * scale,
                cardWidth, bronzeTitleHeight);
            bracketPane.getChildren().add(title);
            addMatchCard(bracketPane, thirdPlace, new Point2D(finalPosition.getX(), bronzeTop + cardHeight / 2),
                cardWidth, cardHeight, fontSize, reveal);
        }
    }

    /**
     * This function draws a read-only match card using the same styling for championship and bronze games
     * @param bracketPane The diagram receiving the card
     * @param game The game to display
     * @param position The card's horizontal position and vertical center
     * @param cardWidth The common width for this bracket
     * @param cardHeight The height of both player rows
     * @param fontSize The readable font size for this bracket density
     * @param reveal When provided, collects the positions the animation will fill
     */
    private static void addMatchCard(Pane bracketPane, Game game, Point2D position, double cardWidth,
        double cardHeight, double fontSize, RoundReveal reveal)
    {
        VBox card = new VBox();
        card.setUserData(game);
        card.getStyleClass().add("bracket-match");
        card.setManaged(false);
        card.setMouseTransparent(true);
        card.getChildren().addAll(createPlayerLabel(game, game.getSlotA(), cardHeight, fontSize, reveal),
            createPlayerLabel(game, game.getSlotB(), cardHeight, fontSize, reveal));
        card.resizeRelocate(position.getX(), position.getY() - cardHeight / 2, cardWidth, cardHeight);
        bracketPane.getChildren().add(card);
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
    private static void positionGame(Game game, int roundIndex, double top, double span,
        double left, double columnWidth, Map<Game, Point2D> positions)
    {
        positions.put(game, new Point2D(left + roundIndex * columnWidth, top + span / 2));
        // The first shown round's players came from rounds left out of a large bracket.
        if(roundIndex == 0) return;
        Game first = game.getSlotA().getSourceGame();
        Game second = game.getSlotB().getSourceGame();
        if(first != null)
            positionGame(first, roundIndex - 1, top, span / 2, left, columnWidth, positions);
        if(second != null)
            positionGame(second, roundIndex - 1, top + span / 2, span / 2, left, columnWidth, positions);
    }

    /**
     * This function connects an earlier match to the correct player slot using horizontal and vertical segments
     * @param bracketPane The diagram receiving the path
     * @param slot The destination slot
     * @param destination The center of the destination match
     * @param offset The vertical offset of this player slot
     * @param cardWidth The match card width
     * @param positions The original bracket positions
     */
    private static void drawConnection(Pane bracketPane, Game.Slot slot, Point2D destination, double offset,
        double cardWidth, Map<Game, Point2D> positions)
    {
        Game source = slot.getSourceGame();
        if(source == null)
            return;
        Point2D start = positions.get(source);
        // A game left out of a large bracket has no card to connect from.
        if(start == null)
            return;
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
     * @param game The match containing the player position
     * @param slot The player position
     * @param cardHeight The combined height of both player rows
     * @param fontSize The readable font size for this bracket density
     * @param reveal When provided, collects the positions the animation will fill
     * @return The read-only player label
     */
    private static Label createPlayerLabel(Game game, Game.Slot slot, double cardHeight, double fontSize, RoundReveal reveal)
    {
        Player player = slot.getPlayer();
        int revealOrder = reveal == null ? 0 : reveal.order(game, slot, player);
        boolean showPlayer = revealOrder == 0 && player != null;
        int seed = reveal != null && reveal.openingGames().contains(game) ? originalSeed(slot) : slot.getSeed();
        String name = seed > 0 ? "Seed " + seed : "TBD";
        if(showPlayer)
            name = player.getName();
        Label label = new Label(name);
        label.getStyleClass().add("bracket-player");
        label.setStyle("-fx-font-size: " + fontSize + "px;");
        label.setMinHeight((cardHeight - 7) / 2);
        label.setPrefHeight((cardHeight - 7) / 2);
        label.setMaxHeight(Region.USE_PREF_SIZE);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        if(showPlayer)
            setCardColour(label, player.getColour());
        else
            label.setBackground(PLACEHOLDER_BACKGROUND);
        if(!showPlayer && (seed > 0 || revealOrder > 0))
            label.getStyleClass().add("bracket-seed-slot");
        if(revealOrder > 0)
            reveal.slots().add(new RevealSlot(revealOrder, player, label));
        return label;
    }

    public static void setCardColour(Label card, Color colour)
    {
        card.setBackground(DynamicColouringUtilities.bracketCardBackground(colour));
    }

    /**
     * Keeps a layout value between its readable minimum and preferred maximum
     * @param value The proposed value
     * @param minimum The minimum value
     * @param maximum The maximum value
     * @return The constrained value
     */
    private static double clamp(double value, double minimum, double maximum)
    {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
