package ui.bracket;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import model.Player;
import model.Schedule;
import ui.motion.ScrollBarFade;
import ui.motion.TextMotion;
import ui.style.ViewerHeading;

/**
 * This class displays the existing playoff games in a separate read-only window
 * It follows winner connections rather than the editable schedule order
 * @author William Shaw
 */
public final class BracketView
{
    /** A new shape fades the old bracket out completely before the new one fades in. */
    private static final Duration FADE_OUT = Duration.millis(200);
    private static final Duration FADE_IN = Duration.millis(300);

    @FXML private BorderPane bracketRoot;
    @FXML private ScrollPane bracketScrollPane;
    @FXML private Pane bracketPane;
    @FXML private VBox bracketHeader;
    @FXML private Label bracketStatusLabel;

    private BracketDiagram.Games games;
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
     * This function redraws the bracket when the available window space changes
     */
    @FXML
    private void initialize()
    {
        bracketHeader.getChildren().addFirst(new ViewerHeading("Playoffs"));
        textMotion = new TextMotion(bracketRoot);
        ScrollBarFade.install(bracketScrollPane);
        advance = new BracketAdvance(bracketPane, label -> label.getBackground() == BracketDiagram.PLACEHOLDER_BACKGROUND,
            BracketDiagram.PLACEHOLDER_BACKGROUND);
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
            .append(BracketDiagram.isShowable(schedule) ? ":from" + schedule.firstShownPlayoffRound(BracketDiagram.MAX_PLAYERS) : ":hidden");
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
        games = new BracketDiagram.Games(schedule);
        numPlayers = schedule.getPlayoffPlayerCount();
        showable = BracketDiagram.isShowable(schedule);
        if(numPlayers == 0)
            bracketStatusLabel.setText("No playoff bracket");
        else if(!showable)
            bracketStatusLabel.setText(BracketDiagram.LIMIT_MESSAGE);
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
        BracketDiagram.draw(bracketPane, games, viewport.getWidth(), viewport.getHeight(), null);
        // Every redraw reads the live games, so whichever one shows a player who has just advanced loads them in.
        advance.redrawn(BracketDiagram::colourInSlot, reshape == null);
    }
}
