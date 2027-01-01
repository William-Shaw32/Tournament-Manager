package ui.scoreboard;

import java.util.List;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableDoubleValue;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import model.Game;
import model.Player;
import model.Schedule;
import model.Tournament;
import ui.help.HelpDatapad;
import ui.help.HelpTopic;
import ui.input.ScoreSpinnerFactory;
import ui.input.WholeNumberFormatter;
import ui.motion.SpinnerMotion;
import ui.motion.TextMotion;
import ui.sound.ButtonSounds;
import ui.style.PlayerBackgrounds;

/** The centre panel: the game being played and its score, and the buttons that move the tournament along. */
public final class ScoreboardPanel
{
    /**
     * What the panel asks for when it is used
     * @param endGame Ends the game, or takes whichever step the same button is offering
     * @param startOrEnd Starts or ends the whole tournament
     */
    public record Actions(Runnable endGame, Runnable startOrEnd) {}

    /** The game that was on the scoreboard, kept so it can animate away once something else has replaced it. */
    public record Leaving(Player first, Player second, ScoreboardTransition.FinishedGame look) {}

    /** How long the winner's flare lasts before the game leaves. */
    public static final double FLARE_MILLIS = ScoreboardTransition.FLARE_MILLIS;

    private static final PseudoClass THIRD_PLACE = PseudoClass.getPseudoClass("third-place");
    private static final PseudoClass CHAMPIONSHIP = PseudoClass.getPseudoClass("championship");
    private static final PseudoClass AWAITING_PLAYOFFS = PseudoClass.getPseudoClass("awaiting-playoffs");
    /** Windows shorter than this shrink the header art to keep the controls below it visible. */
    private static final double FULL_ART_HEIGHT = 700;
    /** Windows shorter than this have less empty room above the playoff heading. */
    private static final double FULL_BANNER_HEIGHT = 720;

    @FXML private ImageView bannerImage;
    /** The room above the scoreboard for the playoff heading, which sits at the bottom of it. */
    @FXML private VBox roundBannerSpace;
    @FXML private HBox scoreboardRoundBanner;
    @FXML private Label scoreboardRoundLabel;
    @FXML private Label player1ScoreLabel;
    @FXML private Label player2ScoreLabel;
    @FXML private Spinner<Integer> player1Spinner;
    @FXML private Spinner<Integer> player2Spinner;
    @FXML private HBox endGameRow;
    @FXML private Button endGameButton;
    @FXML private TextField scoreToWinTextField;
    @FXML private HBox startEndRow;
    @FXML private Button startEndTournamentButton;
    @FXML private Label numGamesRemainingLabel;

    private StackPane root;
    private Tournament tournament;
    private Actions actions;
    private ScoreboardTransition transition;
    private final SixSevenOverlay celebration = new SixSevenOverlay();
    private TextMotion textMotion;
    /** The players shown on the scoreboard, or null while it is empty. */
    private Player first;
    private Player second;
    private int scoreToWin;
    /** Whether End Game could be pressed apart from the score, and whether it is waiting on a valid score. */
    private boolean endGameAvailable;
    private boolean endGameNeedsScore;

    /** Sets the scoreboard up empty, before there is a game to play. */
    @FXML private void initialize()
    {
        startEndTournamentButton.setDisable(true);
        endGameButton.setDisable(true);
        scoreboardRoundBanner.visibleProperty().bind(scoreboardRoundLabel.textProperty().isNotEmpty());
        scoreboardRoundBanner.managedProperty().bind(scoreboardRoundBanner.visibleProperty());
        for(Label card : List.of(player1ScoreLabel, player2ScoreLabel))
            card.setBackground(PlayerBackgrounds.emptyScoreCardBackground());
        for(Spinner<Integer> spinner : List.of(player1Spinner, player2Spinner))
        {
            ScoreSpinnerFactory scores = new ScoreSpinnerFactory(() -> scoreToWin);
            spinner.setValueFactory(scores);
            scores.install(spinner, () -> {
                if(hasGame() && !spinner.isDisabled() && isSixSeven())
                    celebration.playOver(root, List.of(player1Spinner, player2Spinner));
            });
            SpinnerMotion.install(spinner);
            spinner.setDisable(true);
            // End Game lights up only once the score could end the game.
            spinner.valueProperty().addListener((property, before, after) -> {
                updateEndGameButton();
                if(!isSixSeven()) celebration.leave();
            });
        }
        scoreToWinTextField.setTextFormatter(new WholeNumberFormatter());
        scoreToWinTextField.textProperty().addListener((property, before, after) -> {
            scoreToWin = after == null || after.isEmpty() ? 0 : Integer.parseInt(after);
            updateEndGameButton();
        });
    }

    /**
     * Joins the panel to the rest of the screen
     * @param root The main screen, which animations are drawn over
     */
    public void connect(StackPane root, Tournament tournament, Actions actions)
    {
        this.root = root;
        this.tournament = tournament;
        this.actions = actions;
        transition = new ScoreboardTransition(root, player1ScoreLabel, player1Spinner,
            player2ScoreLabel, player2Spinner, endGameButton);
        // On a short screen, the empty room above the playoff heading closes up first and then the picture shrinks.
        double bannerSpace = roundBannerSpace.getPrefHeight();
        roundBannerSpace.prefHeightProperty().bind(Bindings.createDoubleBinding(
            () -> bannerSpace - Math.clamp(FULL_BANNER_HEIGHT - root.getHeight(), 0, FULL_BANNER_HEIGHT - FULL_ART_HEIGHT),
            root.heightProperty()));
        double artHeight = bannerImage.getFitHeight();
        double artAspect = bannerImage.getFitWidth() / artHeight;
        bannerImage.fitHeightProperty().bind(Bindings.createDoubleBinding(
            () -> Math.clamp(artHeight - Math.max(0, FULL_ART_HEIGHT - root.getHeight()), 1, artHeight),
            root.heightProperty()));
        bannerImage.fitWidthProperty().bind(bannerImage.fitHeightProperty().multiply(artAspect));
    }

    /** Animates changes to the panel's text. */
    public void animateText(TextMotion textMotion)
    {
        this.textMotion = textMotion;
        textMotion.install(numGamesRemainingLabel);
        textMotion.installFade(endGameButton);
        textMotion.installFade(startEndTournamentButton);
        textMotion.installFade(scoreboardRoundLabel);
        // The playoff heading fades in when it first appears above the scoreboard.
        scoreboardRoundLabel.textProperty().addListener((property, before, after) -> {
            if((before == null || before.isEmpty()) && after != null && !after.isEmpty())
                textMotion.fadeIn(scoreboardRoundBanner);
        });
    }

    /**
     * Keeps the panel's buttons clear of something that reaches over its left side
     * @param present Whether it is there
     * @param edge How far across the window it reaches, in scene coordinates
     */
    public void keepButtonsClearOf(ObservableBooleanValue present, ObservableDoubleValue edge)
    {
        new ButtonClearance(List.of(endGameRow, startEndRow), present, edge);
    }

    /** Whether a game is still moving on or off the scoreboard. */
    public boolean isMoving() { return transition.isPlaying(); }

    @FXML private void endGame() { actions.endGame().run(); }

    @FXML private void startEndTournament() { actions.startOrEnd().run(); }

    @FXML private void viewScoringHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpTopic.SCORING);
    }

    // ===== Controls =====

    /**
     * Keeps the controls consistent with the stage of the tournament, leaving any score entered so far
     * @param editing Whether play is paused to edit the schedule
     * @param introducing Whether a cutscene that leads into a game is showing
     * @param locked Whether nothing may change because the app is about to restart into an update
     */
    public void refresh(boolean editing, boolean introducing, boolean locked)
    {
        boolean active = tournament.isActive();
        boolean playoffsNext = tournament.isAwaitingPlayoffs();
        boolean finalNext = tournament.isAwaitingFinal();
        boolean victorsNext = tournament.isAwaitingVictors();
        boolean waiting = playoffsNext || finalNext || victorsNext || introducing;
        Game game = tournament.getCurrentGame();
        boolean playing = active && game != null && game.isReady() && !editing && !waiting;

        startEndTournamentButton.setDisable(locked || editing || (!active && tournament.getSchedule().isEmpty()));
        endGameButton.setText(finalNext ? "Start Final" : playoffsNext ? "Start Playoffs"
            : victorsNext ? "Award Victors" : "End Game");
        // Award Victors is a step the players take, styled like Start Playoffs.
        endGameButton.pseudoClassStateChanged(AWAITING_PLAYOFFS, playoffsNext || victorsNext);
        endGameAvailable = !introducing && (playing || (waiting && !editing));
        endGameNeedsScore = playing;
        updateEndGameButton();
        player1Spinner.setDisable(!playing);
        player2Spinner.setDisable(!playing);
        scoreToWinTextField.setDisable(locked || (active && (game == null || waiting)));
    }

    /**
     * Enables End Game only when it can do something. While a game is being played that means a score
     * that can end it, so there is never a warning to dismiss. Starting the playoffs or final needs no score.
     */
    private void updateEndGameButton()
    {
        boolean disable = !endGameAvailable || (endGameNeedsScore && !isScoreWinning());
        if(disable && endGameButton.isFocused() && !endGameButton.isDisabled())
        {
            // A disabled button hands focus to the next control, which would single out the score to win.
            // Rest focus on the screen instead, then give it to the next game's score once that is ready.
            root.requestFocus();
            Platform.runLater(() -> {
                if(root.isFocused() && !player1Spinner.isDisabled()) player1Spinner.requestFocus();
            });
        }
        endGameButton.setDisable(disable);
    }

    /** Offers to end the tournament while it is running, and to start one otherwise. */
    public void showActive(boolean active)
    {
        startEndTournamentButton.setText(active ? "End Tournament" : "Start Tournament");
    }

    public void showGamesRemaining(int games) { numGamesRemainingLabel.setText(Integer.toString(games)); }

    /** Moves focus to the score of the game that is ready, or to the step that comes before it. */
    public void focusNextStep()
    {
        if(player1Spinner.isDisabled()) endGameButton.requestFocus();
        else player1Spinner.requestFocus();
    }

    /** Moves focus to the score, if there is a game to score. */
    public void focusScore()
    {
        if(!player1Spinner.isDisabled()) player1Spinner.requestFocus();
    }

    public void focusStartOrEnd() { startEndTournamentButton.requestFocus(); }

    public void playGameEnded() { ButtonSounds.playGameEnded(endGameButton); }

    // ===== The game =====

    /** Puts the current game on the scoreboard, scoreless. */
    public void showCurrentGame()
    {
        Game game = tournament.getCurrentGame();
        scoreboardRoundLabel.setText(roundHeading(game));
        scoreboardRoundBanner.pseudoClassStateChanged(THIRD_PLACE, game.isThirdPlace());
        scoreboardRoundBanner.pseudoClassStateChanged(CHAMPIONSHIP,
            game == tournament.getSchedule().getChampionshipGame());
        first = game.getPlayerA();
        second = game.getPlayerB();
        player1ScoreLabel.setText(first.getName());
        player2ScoreLabel.setText(second.getName());
        player1ScoreLabel.setBackground(PlayerBackgrounds.scoreCardBackground(first.getColour()));
        player2ScoreLabel.setBackground(PlayerBackgrounds.scoreCardBackground(second.getColour()));
        player1Spinner.getValueFactory().setValue(0);
        player2Spinner.getValueFactory().setValue(0);
    }

    /** The heading over a playoff game, or nothing during the round robin. */
    private String roundHeading(Game game)
    {
        if(!game.isPlayoff()) return "";
        if(game.isThirdPlace()) return "Third Place";
        Schedule schedule = tournament.getSchedule();
        if(game == schedule.getChampionshipGame()) return "Final";
        String roundName = schedule.getRoundName(tournament.getCurrentRoundIndex());
        return switch(roundName)
        {
            case "Quarterfinals", "Semifinals" -> roundName;
            default -> "Playoffs";
        };
    }

    /** Takes the game off the scoreboard and leaves its controls disabled. */
    public void clear()
    {
        // The playoff heading fades away rather than vanishing, however the scoreboard comes to be cleared.
        if(!scoreboardRoundLabel.getText().isEmpty()) textMotion.fadeOut(scoreboardRoundBanner);
        first = null;
        second = null;
        scoreboardRoundLabel.setText("");
        player1ScoreLabel.setText("");
        player2ScoreLabel.setText("");
        player1ScoreLabel.setBackground(PlayerBackgrounds.emptyScoreCardBackground());
        player2ScoreLabel.setBackground(PlayerBackgrounds.emptyScoreCardBackground());
        player1Spinner.getValueFactory().setValue(0);
        player2Spinner.getValueFactory().setValue(0);
        endGameAvailable = false;
        endGameButton.setDisable(true);
        endGameButton.setText("End Game");
        player1Spinner.setDisable(true);
        player2Spinner.setDisable(true);
        scoreToWinTextField.setDisable(true);
    }

    /** Crossfades a player's new name if they are on the scoreboard. */
    public void renamed(Player player, String before)
    {
        if(player != first && player != second) return;
        Label card = player == first ? player1ScoreLabel : player2ScoreLabel;
        card.setText(player.getName());
        textMotion.fadeText(card, before, player.getName());
    }

    public int getFirstScore() { return player1Spinner.getValue(); }

    public int getSecondScore() { return player2Spinner.getValue(); }

    /** Whether any score has been entered for the current game. */
    public boolean hasScore() { return getFirstScore() > 0 || getSecondScore() > 0; }

    /** Whether the score entered could end the game. */
    public boolean isScoreWinning()
    {
        Integer firstScore = player1Spinner.getValue();
        Integer secondScore = player2Spinner.getValue();
        return firstScore != null && secondScore != null
            && Tournament.isWinningScore(firstScore, secondScore, scoreToWin);
    }

    /** Whether the score reads 6–7 from top to bottom, which the band celebrates. */
    private boolean isSixSeven()
    {
        return Integer.valueOf(6).equals(player1Spinner.getValue())
            && Integer.valueOf(7).equals(player2Spinner.getValue());
    }

    // ===== Changing games =====

    private boolean hasGame() { return first != null && second != null; }

    /** Copies the game that is about to be replaced, or gives null when the scoreboard is empty. */
    public Leaving capture()
    {
        return hasGame()
            ? new Leaving(first, second, transition.capture(first.getColour(), second.getColour())) : null;
    }

    /** Copies the game that is about to end, whose winner flares before it leaves. */
    public Leaving captureResult()
    {
        return new Leaving(first, second, transition.capture(first.getColour(), second.getColour(),
            getFirstScore() > getSecondScore()));
    }

    /** Whether the scoreboard still shows the same players as when this was captured. */
    public boolean isStillShowing(Leaving leaving)
    {
        return leaving != null && hasGame() && first == leaving.first() && second == leaving.second();
    }

    /** Animates the old game away and loads in the one now on the scoreboard, if there is one. */
    public void swap(Leaving leaving)
    {
        if(leaving == null) return;
        transition.play(leaving.look(), hasGame() ? first.getColour() : null, hasGame() ? second.getColour() : null, null);
    }

    /**
     * Animates the old game away and leaves the scoreboard empty until a cutscene opens
     * @param leaving The old game, or null when the scoreboard was already empty
     * @param cutscene Opens the cutscene
     * @param opensAt The earliest it may open, measured from now
     */
    public void unloadBefore(Leaving leaving, Runnable cutscene, double opensAt)
    {
        if(leaving == null) transition.waitThen(opensAt, cutscene);
        else transition.play(leaving.look(), null, null, cutscene, opensAt);
    }

    /** Loads in a game that was put on the scoreboard while it was empty or out of sight. */
    public void loadIn()
    {
        if(hasGame()) transition.playLoad(first.getColour(), second.getColour());
    }

    /** Leaves the scoreboard as it is until a cutscene opens. */
    public void waitBefore(Runnable cutscene, double opensAt) { transition.waitThen(opensAt, cutscene); }

    /** Ends any change of games now, opening a cutscene that was waiting for it. */
    public void finishTransition() { transition.finish(); }
}
