package ui.main;

// Java imports
import ui.bracket.BracketController;
import ui.cutscene.ChampionshipEntrance;
import ui.cutscene.FinalIntro;
import ui.cutscene.OpeningIntro;
import ui.cutscene.PlayoffIntro;
import ui.cutscene.PodiumIntro;
import ui.gamelog.GameHistoryView;
import ui.help.HelpDatapad;
import ui.motion.PageMarker;
import ui.motion.ScheduleReveal;
import ui.motion.ScheduleSlide;
import ui.motion.TableReorder;
import ui.motion.ViewerPortal;
import ui.style.MusicianSprite;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

// Custom imports
import model.Game;
import model.Player;
import model.Schedule;
import model.ScheduleBuilder;
import model.ScheduleFeasibility;
import model.ScheduleRebuilder;
import model.TournamentStandings;
import javafx.application.Platform;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.util.Duration;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;

// Javafx imports
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import ui.dialog.AddPlayerDialog;
import ui.sound.ButtonSounds;
import ui.style.DynamicColouringUtilities;
import ui.cursor.PaddleCursor;
import ui.style.PlayerColours;
import ui.motion.TextMotion;
import ui.motion.VisibilityFade;
import ui.motion.FloatingNotice;
import ui.motion.ScrollBarFade;
import ui.motion.SpinnerMotion;

/**
 * This is the main controller class for the main-view fxml file
 * It acts as an intermediary layer between the UI and the data classes
 * It handles input, output, binding, and configuration for the UI
 * @author William Shaw
 */
public class MainController
{
    // A brief look at the finished trophy before a cutscene takes over.
    private static final double AWARD_LANDING_MILLIS = 160;
    /** Hiding the schedule is a rare, small change, so it fades as quickly as the controls do. */
    private static final Duration SCHEDULE_FADE = Duration.millis(220);

    // UI objects
    @FXML private StackPane root;
    @FXML private HBox mainHBox;
    @FXML private ImageView bannerImage;
    @FXML private Spinner<Integer> gamesEachSpinner;
    @FXML private Spinner<Integer> playersAdvancingSpinner;
    @FXML private CheckBox thirdPlaceGameCheckBox;
    @FXML private Pagination roundsPagination;
    @FXML private Label roundTitleLabel;
    @FXML private ListView<Game> scheduleListView;
    @FXML private VBox rightVBox;
    @FXML private VBox rightTopVBox;
    @FXML private VBox rightCenterVBox;
    @FXML private Region paginationVSpacer;
    @FXML private ToggleButton hideScheduleToggle;
    @FXML private StackPane roundsStackPane;
    @FXML private ToggleButton editScheduleToggle;
    @FXML private Button viewBracketButton;
    @FXML private Button viewGameHistoryButton;
    @FXML private Button generateScheduleButton;
    @FXML private Button startEndTournamentButton;
    @FXML private Label numGamesRemainingLabel;
    @FXML private Button addPlayerButton;
    @FXML private TableView<Player> playersTableView;
    @FXML private TableColumn<Player, String> nameColumn;
    @FXML private TableColumn<Player, Integer> winsColumn;
    @FXML private TableColumn<Player, Integer> playedColumn;
    @FXML private TableColumn<Player, Double> ratioColumn;
    @FXML private VBox leftVBox;
    @FXML private VBox leftTopVBox;
    @FXML private Button removePlayerButton;
    @FXML private Label statsLabel;
    @FXML private HBox scoreboardRoundBanner;
    @FXML private Label scoreboardRoundLabel;
    @FXML private Label player1ScoreLabel;
    @FXML private Label player2ScoreLabel;
    @FXML private Spinner<Integer> player1Spinner;
    @FXML private Spinner<Integer> player2Spinner;
    @FXML private Button endGameButton;
    @FXML private TextField scoreToWinTextField;

    // Data objects
    private ArrayList<Player> players = new ArrayList<>();
    private Schedule schedule = new Schedule();
    private Player selectedPlayer; 
    private PlayerRowAnimation playerRowAnimation;
    private DiscountSweep discountSweep;
    private ScheduleReveal scheduleReveal;
    private ScheduleDrag scheduleDrag;
    private ScoreboardTransition scoreboardTransition;
    private StandingAward standingAward;
    private TableReorder<Player> standingsReorder;
    private TextMotion textMotion;
    private int shownRound = -1;
    private ScheduleSlide scheduleSlide;
    private Timeline scheduleFade;
    private PageMarker pageMarker;
    private FloatingNotice bracketLimitNotice;
    private Schedule shownSchedule;
    private Game currentGame;
    private final Set<Game> startedPlacementGames = Collections.newSetFromMap(new IdentityHashMap<>());
    private OpeningIntro openingIntro;
    private boolean cutscenePending;
    private PlayoffIntro playoffIntro;
    private FinalIntro finalIntro;
    private PodiumIntro podiumIntro;
    private Player playerA;
    private Player playerB;
    private Stage bracketStage;
    private BracketController bracketController;
    private Stage historyStage;
    private GameHistoryView historyView;

    // Primatives
    private AtomicBoolean dragDropEnabled = new AtomicBoolean(false);
    private AtomicInteger currentGameIndex = new AtomicInteger(0);
    private AtomicInteger displayedRoundStart = new AtomicInteger(0);
    private ArrayList<Player> seedOrder = new ArrayList<>();
    private Map<Player, Player.Statistics> standingsBaseline = new IdentityHashMap<>();
    // A round robin with no playoffs waits after its last game until Award Victors is pressed, so playoffs
    // or more games can still be added. Pressing it awards the placings and ends the tournament.
    private boolean victorsAwarded;
    private boolean updatingPlayers;
    private boolean editingBracket;
    private boolean lengthRegenerationPending;
    private BooleanProperty tournamentIsActive = new SimpleBooleanProperty(false);
    private int numGamesRemaining = 0;
    private double firstPlayerHue;
    private int scoreToWin;
    /** Whether End Game could be pressed apart from the score, and whether it is waiting on a valid score. */
    private boolean endGameAvailable;
    private boolean endGameNeedsScore;
    /** Whether Generate gave up focus while it was disabled for the reveal, to take it back afterwards. */
    private boolean generateFocusResting;
    /** Whether the opening ceremony of a bracket-only tournament hands straight over to the playoff animation. */
    private boolean openingLeadsToPlayoffIntro;

    /**
     * This is the initialize functiton for the main controller
     * JavaFX calls it when the main-view loads
     */
    @FXML
    private void initialize()
    {
        OpeningIntro.preloadArena();
        MusicianSprite.preloadPortraits();
        ButtonSounds.muteWhile(addPlayerButton, tournamentIsActive);
        ButtonSounds.muteWhile(removePlayerButton, tournamentIsActive);
        playersTableView.setVisible(false);
        statsLabel.setVisible(false);
        startEndTournamentButton.setDisable(true);
        endGameButton.setDisable(true);
        player1ScoreLabel.setBackground(DynamicColouringUtilities.emptyScoreCardBackground());
        player2ScoreLabel.setBackground(DynamicColouringUtilities.emptyScoreCardBackground());
        player1Spinner.setDisable(true);
        player2Spinner.setDisable(true);
        scoreboardRoundBanner.visibleProperty().bind(scoreboardRoundLabel.textProperty().isNotEmpty());
        scoreboardRoundBanner.managedProperty().bind(scoreboardRoundBanner.visibleProperty());
        roundsPagination.setDisable(true);
        editScheduleToggle.setDisable(true);
        viewBracketButton.setDisable(true);
        viewBracketButton.setTooltip(new Tooltip("View Bracket"));
        generateScheduleButton.setDisable(true);
        root.setFocusTraversable(true);
        MainControllerUtilities.configurePlayerSpinners(player1Spinner, player2Spinner, () -> scoreToWin);
        // Configures the behaviour of the players advancing spinner
        MainControllerUtilities.configurePlayersAdvancingSpinner(playersAdvancingSpinner);
        // Configures the behaviour of the ganes each spinner
        MainControllerUtilities.configureGamesEachSpinner(gamesEachSpinner);
        for(Spinner<Integer> spinner : List.of(player1Spinner, player2Spinner, gamesEachSpinner, playersAdvancingSpinner))
            SpinnerMotion.install(spinner);
        gamesEachSpinner.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(tournamentIsActive.get())
            {
                event.consume();
                showGamesEachAdjustment();
            }
        });
        gamesEachSpinner.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if(tournamentIsActive.get())
            {
                switch(event.getCode())
                {
                    case UP, DOWN, PAGE_UP, PAGE_DOWN, HOME, END, ENTER, SPACE -> {
                        event.consume();
                        showGamesEachAdjustment();
                    }
                    default -> { }
                }
            }
        });
        gamesEachSpinner.addEventFilter(ScrollEvent.SCROLL, event -> {
            if(tournamentIsActive.get()) event.consume();
        });
        // Clears the existing schedule when the number of games each is changed
        gamesEachSpinner.valueProperty().addListener((obs, oldValue, newValue) -> {
            if(!updatingPlayers && !tournamentIsActive.get())
                clearSchedule();
        });
        // Clears setup schedules when the qualifying count changes, leaving live edits pending until confirmation
        playersAdvancingSpinner.valueProperty().addListener((obs, oldValue, newValue) -> {
            if(updatingPlayers)
                return;
            if(!tournamentIsActive.get())
                clearSchedule();
            else
                updateTournamentControls();
        });
        // Treats the third place preference like the other setup parameters
        thirdPlaceGameCheckBox.selectedProperty().addListener((obs, oldValue, newValue) -> {
            if(!updatingPlayers && !tournamentIsActive.get())
                clearSchedule();
        });
        // The bright marker slides from the page that was shown to the new one.
        pageMarker = new PageMarker(root, roundsPagination);
        // Creates an event listener for viewing a different round
        roundsPagination.currentPageIndexProperty().addListener(
            (obs, oldIndex, newIndex) -> displayRound()
        );
        // Configures the dynamic behaviour of the schedule list view
        MainControllerUtilities.configureScheduleListView(scheduleListView, root, editScheduleToggle);
        scheduleReveal = new ScheduleReveal(scheduleListView, this::updateScheduleActions);
        scheduleSlide = new ScheduleSlide(root, scheduleListView);
        rightVBox.heightProperty().addListener((obs, o, n) -> resizeSchedule());
        rightTopVBox.heightProperty().addListener((obs, o, n) -> resizeSchedule());
        // Makes the schedule list view draggable
        scheduleDrag = DragDropUtilities.configureDragDrop(scheduleListView, root, MainControllerUtilities::createScheduleMatchup,
        game -> MainControllerUtilities.getPlacementGameAccent(game.isThirdPlace() ? 3 : game == schedule.getChampionshipGame() ? 1 : 0),
        this::reorderGame, dragDropEnabled, () -> scheduleReveal.isPlaying() || scheduleSlide.isPlaying(),
        () -> player1Spinner.getValue() > 0 || player2Spinner.getValue() > 0,
        currentGameIndex, displayedRoundStart,
        () -> scheduleReveal.slideTo(MainControllerUtilities.getPreferredScheduleHeight(
            scheduleListView, rightVBox, rightTopVBox, roundsPagination, paginationVSpacer)));
        MainControllerUtilities.configurePlayersTable(playersTableView, removePlayerButton, player -> standingAward.isHeld(player));
        ScrollBarFade.install(playersTableView);
        // The bracket button stays disabled for a bracket too large to show. Clicking it anyway explains why,
        // with the same notice as a locked game.
        bracketLimitNotice = new FloatingNotice(root, BracketController.LIMIT_MESSAGE);
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(!viewBracketButton.isDisabled() || schedule.getPlayoffPlayerCount() <= BracketController.MAX_PLAYERS
                || BracketController.isShowable(schedule) || !viewBracketButton.isVisible()) return;
            Bounds button = viewBracketButton.localToScene(viewBracketButton.getLayoutBounds());
            if(button == null || !button.contains(event.getSceneX(), event.getSceneY())) return;
            bracketLimitNotice.show(button, button.getCenterX(), true);
        });
        ScrollBarFade.installStyled(scheduleListView);
        playerRowAnimation = new PlayerRowAnimation(root, playersTableView);
        // Newly discounted games are struck through only once the removal has fully played out.
        discountSweep = new DiscountSweep(scheduleListView,
            () -> playerRowAnimation.isPlaying() || scheduleReveal.isPlaying() || scheduleSlide.isPlaying()
                || pageMarker.isPlaying());
        scoreboardTransition = new ScoreboardTransition(root, player1ScoreLabel, player1Spinner,
            player2ScoreLabel, player2Spinner, endGameButton);
        standingAward = new StandingAward(root, playersTableView, nameColumn);
        standingsReorder = new TableReorder<>(root, playersTableView);
        MainControllerUtilities.configureNameColumn(nameColumn, player -> standingAward.isHeld(player));
        // Configures the dynamic behaviour of the players table view
        // The table fills the players panel below its heading, so it follows that panel's size.
        leftVBox.heightProperty().addListener((obs, o, n) ->
            MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox));
        leftTopVBox.heightProperty().addListener((obs, o, n) ->
            MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox));
        // Configures the players table columns (Particularily the refresh maping)
        MainControllerUtilities.configureAllTableColumns(nameColumn, winsColumn, playedColumn, ratioColumn);
        textMotion = new TextMotion(root);
        textMotion.install(winsColumn);
        textMotion.install(playedColumn);
        textMotion.installFade(ratioColumn);
        textMotion.install(numGamesRemainingLabel);
        for(Button action : List.of(endGameButton, generateScheduleButton, startEndTournamentButton))
            textMotion.installFade(action);
        textMotion.installFade(scoreboardRoundLabel);
        // The playoff heading fades in when it first appears above the scoreboard.
        scoreboardRoundLabel.textProperty().addListener((property, before, after) -> {
            if((before == null || before.isEmpty()) && after != null && !after.isEmpty())
                textMotion.fadeIn(scoreboardRoundBanner);
        });
        // Lister to cache the selected player whenever a row of the table view is selected
        playersTableView.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldP, newP) -> {
                selectedPlayer = newP;
                updateTournamentControls();
            }
        );
        removePlayerButton.setDisable(true);
        // Scale the header art on short windows to keep the tournament controls visible.
        double bannerHeight = bannerImage.getFitHeight();
        double bannerAspect = bannerImage.getFitWidth() / bannerHeight;
        bannerImage.fitHeightProperty().bind(Bindings.createDoubleBinding(
            () -> Math.clamp(bannerHeight - Math.max(0, 700 - root.getHeight()), 1, bannerHeight), root.heightProperty()));
        bannerImage.fitWidthProperty().bind(bannerImage.fitHeightProperty().multiply(bannerAspect));
        // Configures score to win texxt field to take only digits
        MainControllerUtilities.configureScoreToWinTextField(scoreToWinTextField);
        // Listens for changes in the score to win label
        scoreToWinTextField.textProperty().addListener((obs, oldText, newText) -> {
            if (newText == null || newText.isEmpty()) {
                scoreToWin = 0;
                updateEndGameButton();
                return;
            }
            scoreToWin = Integer.parseInt(newText);
            updateEndGameButton();
        });
        // End Game lights up only once the score could end the game.
        player1Spinner.valueProperty().addListener((property, before, after) -> updateEndGameButton());
        player2Spinner.valueProperty().addListener((property, before, after) -> updateEndGameButton());
    }



    // ===========================================================================================================================================
    // Event Handlers (Called through fxml)
    // ===========================================================================================================================================

    /** Opens the Round Robin page from the Games Each info button. */
    @FXML
    private void viewGamesEachHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpDatapad.Topic.ROUND_ROBIN);
    }

    /** Opens the Playoffs page from its info button. */
    @FXML
    private void viewPlayoffSpotsHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpDatapad.Topic.PLAYOFFS);
    }

    /** Opens the Scoring page from the info button beside the score to win. */
    @FXML
    private void viewScoringHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpDatapad.Topic.SCORING);
    }

    /**
     * Opens the read-only history window or brings the existing window to the front
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void viewGameHistory(ActionEvent e)
    {
        if(historyStage != null && historyStage.isShowing()) showGameHistory();
        else ViewerPortal.openAfterClick(root.getScene().getWindow(), this::showGameHistory);
    }

    /** Builds the game log on first use and opens it with the current schedule. */
    private void showGameHistory()
    {
        if(schedule.isEmpty()) return;
        if(historyStage == null)
        {
            Stage owner = (Stage)root.getScene().getWindow();
            historyView = new GameHistoryView();
            historyStage = new Stage();
            historyStage.initOwner(owner);
            historyStage.setTitle("View Game Log");
            historyStage.getIcons().addAll(owner.getIcons());
            historyStage.setScene(new Scene(historyView));
            ViewerPortal.enableClosing(historyStage);
            historyStage.setMinWidth(660);
            Rectangle2D screen = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
                owner.getWidth(), owner.getHeight()).getFirst().getVisualBounds();
            historyStage.setWidth(Math.min(860, screen.getWidth() * 0.9));
            historyStage.setHeight(Math.min(660, screen.getHeight() * 0.9));
        }
        historyView.refresh(schedule);
        ViewerPortal.show(historyStage);
        historyView.applyCss();
        double windowFrameHeight = Math.max(0, historyStage.getHeight() - historyStage.getScene().getHeight());
        double minimumHeight = Math.ceil(historyView.minHeight(-1) + windowFrameHeight);
        historyStage.setMinHeight(minimumHeight);
        if(historyStage.getHeight() < minimumHeight) historyStage.setHeight(minimumHeight);
        historyStage.toFront();
        historyStage.requestFocus();
    }

    /** Opens the read-only bracket window or brings the existing window to the front. */
    @FXML
    private void viewBracket(ActionEvent e)
    {
        if(bracketStage != null && bracketStage.isShowing()) showBracket();
        else ViewerPortal.openAfterClick(root.getScene().getWindow(), this::showBracket);
    }

    /** Builds or refreshes the bracket before its portal takes the first snapshot. */
    private void showBracket()
    {
        if(!BracketController.isShowable(schedule))
            return;
        if(bracketStage == null)
        {
            try
            {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bracket-view.fxml"));
                Parent bracketRoot = loader.load();
                bracketController = loader.getController();
                Stage owner = (Stage)root.getScene().getWindow();
                Stage window = new Stage();
                window.initOwner(owner);
                window.setTitle("View Playoff Bracket");
                window.getIcons().addAll(owner.getIcons());
                window.setScene(new Scene(bracketRoot));
                ViewerPortal.enableClosing(window);
                window.setMinWidth(560);
                window.setMinHeight(400);
                Rectangle2D screen = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
                    owner.getWidth(), owner.getHeight()).get(0).getVisualBounds();
                // A large bracket opens sized for only the rounds it shows.
                int numRounds = BracketController.shownRoundCount(schedule);
                int capacity = 1 << numRounds;
                window.setWidth(Math.min(screen.getWidth() * 0.92, Math.max(760, numRounds * 240 + 80)));
                double minimumHeight = schedule.getThirdPlaceGame() == null ? 500 : 540;
                window.setHeight(Math.min(screen.getHeight() * 0.92, Math.max(minimumHeight, capacity / 2 * 82 + 130)));
                window.setX(screen.getMinX() + (screen.getWidth() - window.getWidth()) / 2);
                window.setY(screen.getMinY() + (screen.getHeight() - window.getHeight()) / 2);
                bracketStage = window;
            }
            catch(IOException exception)
            {
                ViewerPortal.showAndWait(MainControllerUtilities.createBasicAlert(Alert.AlertType.ERROR, "Bracket View",
                    "Unable to open bracket", exception.getMessage()));
                return;
            }
        }
        refreshBracketView();
        ViewerPortal.show(bracketStage);
        bracketStage.toFront();
        bracketStage.requestFocus();
    }


    /**
     * This function generates a schedule when the user clicks the generate schedule button
     * During preliminary play it enters bracket editing or confirms the pending bracket changes
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void generateSchedule(ActionEvent e)
    {
        if(tournamentIsActive.get())
        {
            editBracket();
            return;
        }
        if(scheduleReveal.isPlaying() && !scheduleReveal.isClearing()) return;
        scheduleReveal.stop();
        if(players.size() < 2)
            return;
        int numGamesEach = gamesEachSpinner.getValue();
        // The spinner only offers even lengths for an odd roster, so this cannot be reached by stepping.
        if(numGamesEach % 2 == 1 && players.size() % 2 == 1)
            return;
        schedule = numGamesEach == 0 ? new Schedule() : new ScheduleBuilder(players, numGamesEach).build();
        schedule.setPlayoffs(playersAdvancingSpinner.getValue(), thirdPlaceGameChosen());
        currentGameIndex.set(0);
        refreshSchedule();
        roundsPagination.setCurrentPageIndex(0);
        if(rightCenterVBox.isVisible()) scheduleReveal.play();
        // An open game log reveals the same round alongside it, under the same sound.
        if(historyView != null && historyStage.isShowing()) historyView.reveal(0, -1, null);
        ButtonSounds.playScheduleGenerated(generateScheduleButton);
    }  

    /**
     * This function hides or shows the schedule when the user clicks the toggle schedule button
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void toggleHideSchedule(ActionEvent e)
    {
        if(hideScheduleToggle.isSelected())
        {
            scheduleDrag.interrupt();
            scheduleReveal.stop();
            scheduleSlide.stop();
        }
        fadeSchedule(!hideScheduleToggle.isSelected());
    }

    /** Fades the schedule and its rounds out before hiding them, or shows them and fades them back in. */
    private void fadeSchedule(boolean show)
    {
        if(scheduleFade != null) scheduleFade.stop();
        List<Node> parts = List.of(rightCenterVBox, roundsStackPane);
        if(show) for(Node part : parts)
        {
            if(!part.isVisible()) part.setOpacity(0);
            part.setVisible(true);
        }
        scheduleFade = new Timeline(new KeyFrame(SCHEDULE_FADE, parts.stream()
            .map(part -> new KeyValue(part.opacityProperty(), show ? 1 : 0, Interpolator.EASE_BOTH)).toArray(KeyValue[]::new)));
        scheduleFade.setOnFinished(event -> {
            scheduleFade = null;
            if(show) return;
            for(Node part : parts)
            {
                part.setVisible(false);
                part.setOpacity(1);
            }
        });
        scheduleFade.play();
    }

    /**
     * This function swwitches the schedule to and from edit-enabled when the user clicks the edit schedule button
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void toggleEditSchedule(ActionEvent e)
    {
        if(editingBracket)
            return;
        if(editScheduleToggle.isSelected())
        {
            dragDropEnabled.set(true);
        }
        else if(!editScheduleToggle.isSelected())
        {
            dragDropEnabled.set(false);
        }   
    }

    /**
     * This function starts or ends the tournament when the user clicks the start/end tournament button
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void startEndTournament(ActionEvent e)
    {
        scoreboardTransition.finish();
        if(editingBracket || isIntroPlaying())
            return;
        standingAward.finish();
        if(tournamentIsActive.get() == false)
            startTournament();
        else if(tournamentIsActive.get() == true)
            endTournament();
    }

    /**
     * This function is called when the user presses the add player button
     * It creates an empty player with a dynamically generated colour
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void addPlayer(ActionEvent e)
    {
        if(tournamentIsActive.get())
        {
            addPlayerDuringTournament();
            return;
        }
        // The table and its heading fade in with the first player.
        VisibilityFade.show(playersTableView, true);
        VisibilityFade.show(statsLabel, true);
        String name = nextPlayerName();
        // Each new roster starts from a random hue, and every colour after it fills the biggest gap left.
        if(players.isEmpty())
            firstPlayerHue = Math.random() * 360;
        Player newPlayer = new Player(name, nextPlayerColour());
        players.add(newPlayer);
        seedOrder.add(newPlayer);
        updatingPlayers = true;
        resetPlayoffSettings();
        MainControllerUtilities.updatePlayersAdvancingSpinner(playersAdvancingSpinner, players.size());
        double tableHeight = playersTableView.getHeight();
        playersTableView.getItems().add(newPlayer);
        MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox);
        MainControllerUtilities.easeTableGrowth(playersTableView, tableHeight);
        playerRowAnimation.added(newPlayer);
        if(players.size() >= 2)
        {
            followRoster(players.size()-2);
            gamesEachSpinner.setDisable(false);
            generateScheduleButton.setDisable(false);
        }
        updatingPlayers = false;
        clearSchedule();
    }

    /**
     * A roster change during setup starts the playoff settings over, just as Games Each returns to a full
     * round robin: no playoff spots and no third place game.
     */
    private void resetPlayoffSettings()
    {
        playersAdvancingSpinner.getValueFactory().setValue(0);
        thirdPlaceGameCheckBox.setSelected(false);
    }

    /** The colour that stands apart most from everyone on the roster, which a removed player's gap can supply. */
    private Color nextPlayerColour()
    {
        return PlayerColours.next(players.stream().map(Player::getColour).toList(), firstPlayerHue);
    }

    /** Temporary names reflect the new roster size and may be duplicated. */
    private String nextPlayerName()
    {
        return "Player " + (players.size() + 1);
    }

    /** Adds exactly one player only after a feasible length has been confirmed. */
    private void addPlayerDuringTournament()
    {
        if(editingBracket || playerEntryClosed()) return;
        if(blockPlayerChangeForActiveScore()) return;
        Player newcomer = new Player(nextPlayerName(), nextPlayerColour());
        ArrayList<Player> expanded = new ArrayList<>(players);
        expanded.add(newcomer);
        ScheduleFeasibility.Options options = new ScheduleFeasibility(expanded, schedule)
            .nearestOptions(gamesEachSpinner.getValue());
        int playoffGames = 0;
        for(Schedule.Round round : schedule.getPlayoffRounds()) playoffGames += round.getGames().size();
        int completedGames = schedule.getCountedGamesPlayed();
        AddPlayerDialog dialog = new AddPlayerDialog(options, gamesEachSpinner.getValue(), expanded.size(),
            playoffGames, completedGames);
        Optional<Integer> selected = showRosterDialog(dialog);
        if(selected.isEmpty()) return;

        // Build first: cancellation or a construction failure cannot partially change the roster.
        Schedule rebuilt = ScheduleRebuilder.rebuild(expanded, schedule, selected.get());
        ChangeStart start = beginChange();
        players.add(newcomer);
        seedOrder.add(newcomer);
        standingsBaseline.put(newcomer, newcomer.statistics());
        players.sort(null);
        schedule = rebuilt;
        updatingPlayers = true;
        try
        {
            gamesEachSpinner.getValueFactory().setValue(selected.get());
            MainControllerUtilities.updatePlayersAdvancingSpinner(playersAdvancingSpinner, players.size());
        }
        finally { updatingPlayers = false; }
        double tableHeight = playersTableView.getHeight();
        playersTableView.getItems().setAll(players);
        MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox);
        MainControllerUtilities.easeTableGrowth(playersTableView, tableHeight);
        for(Player player : players)
        {
            player.setEliminated(false);
            player.setPlacement(0);
        }
        currentGameIndex.set(schedule.nextUnplayedIndex(0));
        currentGame = schedule.getGame(currentGameIndex.get());
        clearScoreboard();
        refreshSchedule();
        if(currentGame != null) loadCurrentGame();
        updatePlacements();
        playersTableView.getSelectionModel().select(newcomer);
        playerRowAnimation.added(newcomer);
        ButtonSounds.playPlayerAdded(addPlayerButton);
        finishChange(start, 0);
        revealRebuiltSchedule();
    }

    /**
     * This function is called when the user presses the remove player button
     * It removes the selected player from the players list and the players table
     * It caches their colour for reuse when adding new players
     * @param e The action-event that triggered the handler
     */
    @FXML
    private void removePlayer(ActionEvent e)
    {
        if(selectedPlayer == null || !players.contains(selectedPlayer)) return;
        if(tournamentIsActive.get() && editingBracket) return;
        if(tournamentIsActive.get() && players.size() <= 2) return;
        if(tournamentIsActive.get() && playerEntryClosed()) return;
        if(blockPlayerChangeForActiveScore()) return;
        if(tournamentIsActive.get())
        {
            removePlayerDuringTournament();
            return;
        }
        playerRowAnimation.removing(selectedPlayer);
        players.remove(selectedPlayer);
        seedOrder.remove(selectedPlayer);
        updatingPlayers = true;
        resetPlayoffSettings();
        MainControllerUtilities.updatePlayersAdvancingSpinner(playersAdvancingSpinner, players.size());
        playersTableView.getItems().setAll(players);
        MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox);
        followRoster(players.size());
        if(players.size() < 2)
        {
            gamesEachSpinner.setDisable(true);
            generateScheduleButton.setDisable(true);
            gamesEachSpinner.getEditor().clear();
        }
        updatingPlayers = false;
        clearSchedule();
    }

    /**
     * Sets games each back to one fewer than the number of players. It spins when it was already
     * following the roster, and crossfades when it returns from a value the user chose.
     * @param following The value games each had while it still followed the roster
     */
    private void followRoster(int following)
    {
        updateGamesEachStep();
        int target = players.size()-1;
        Runnable change = () -> {
            gamesEachSpinner.getValueFactory().setValue(target);
            gamesEachSpinner.getEditor().setText(String.valueOf(target));
        };
        if(Objects.equals(gamesEachSpinner.getValue(), following)) SpinnerMotion.spin(gamesEachSpinner, change);
        else change.run();
    }

    /**
     * An odd number of players can only each play an even number of games, so games each steps by two
     * for an odd roster. Following the roster always lands on an even length, so stepping stays even.
     */
    private void updateGamesEachStep()
    {
        if(gamesEachSpinner.getValueFactory() instanceof SpinnerValueFactory.IntegerSpinnerValueFactory steps)
            steps.setAmountToStepBy(players.size() % 2 == 1 ? 2 : 1);
    }

    /** Whether the scores entered could end the game: not tied, and someone has reached the score to win. */
    private boolean scoreCanEndGame()
    {
        Integer first = player1Spinner.getValue();
        Integer second = player2Spinner.getValue();
        if(first == null || second == null) return false;
        return !first.equals(second) && (first >= scoreToWin || second >= scoreToWin);
    }

    /**
     * Enables End Game only when it can do something. While a game is being played that means a score
     * that can end it, so there is never a warning to dismiss. Starting the playoffs or final needs no score.
     */
    private void updateEndGameButton()
    {
        boolean disable = !endGameAvailable || (endGameNeedsScore && !scoreCanEndGame());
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

    /** Adds the roster info shortcut to a live Add or Remove confirmation. */
    private Optional<Integer> showRosterDialog(AddPlayerDialog dialog)
    {
        Window owner = root.getScene().getWindow();
        dialog.initOwner(owner);
        dialog.setRosterInfoAction(dialogWindow -> {
            HelpDatapad.close(owner);
            HelpDatapad.show(dialogWindow, HelpDatapad.Topic.ROSTER_CHANGES);
        });
        return ViewerPortal.showAndWait(dialog);
    }

    private void removePlayerDuringTournament()
    {
        Player departing = selectedPlayer;
        ArrayList<Player> remaining = new ArrayList<>(players);
        remaining.remove(departing);
        Schedule preview = schedule.withoutPlayer(departing);
        // More players may have been configured to advance, or play for third, than now remain.
        preview.fitPlayoffsTo(remaining.size());
        var options = new ScheduleFeasibility(remaining, preview).nearestOptions(gamesEachSpinner.getValue());
        int playoffGames = 0;
        for(Schedule.Round round : preview.getPlayoffRounds()) playoffGames += round.getGames().size();
        AddPlayerDialog dialog = new AddPlayerDialog(options, gamesEachSpinner.getValue(), remaining.size(),
            playoffGames, preview.getCountedGamesPlayed(), true);
        Optional<Integer> selected = showRosterDialog(dialog);
        if(selected.isEmpty()) return;

        Schedule rebuilt = ScheduleRebuilder.rebuild(remaining, preview, selected.get());
        Map<Player, Player.Statistics> standings = TournamentStandings.calculate(remaining, rebuilt, standingsBaseline);
        // Commit only after the schedule and standings have both been calculated successfully.
        ChangeStart start = beginChange();
        playerRowAnimation.removing(departing);
        players.remove(departing);
        seedOrder.remove(departing);
        schedule = rebuilt;
        for(Player player : players)
        {
            player.restoreStatistics(standings.get(player));
            player.setEliminated(false);
            player.setPlacement(0);
        }
        players.sort(null);
        updatingPlayers = true;
        try
        {
            gamesEachSpinner.getValueFactory().setValue(selected.get());
            MainControllerUtilities.updatePlayersAdvancingSpinner(playersAdvancingSpinner, players.size());
            if(!editingBracket)
            {
                playersAdvancingSpinner.getValueFactory().setValue(schedule.getPlayoffPlayerCount());
                thirdPlaceGameCheckBox.setSelected(schedule.getThirdPlaceGame() != null);
            }
        }
        finally { updatingPlayers = false; }
        playersTableView.getItems().setAll(players);
        playersTableView.getSelectionModel().clearSelection();
        MainControllerUtilities.resizePlayersTable(playersTableView, leftVBox, leftTopVBox);
        currentGameIndex.set(schedule.nextUnplayedIndex(0));
        currentGame = schedule.getGame(currentGameIndex.get());
        clearScoreboard();
        updatePlacements();
        refreshSchedule();
        if(currentGame != null) loadCurrentGame();
        ButtonSounds.playPlayerRemoved(removePlayerButton);
        // The rest of the table waits for the departing row to go out before closing ranks.
        finishChange(start, PlayerRowAnimation.DEPARTURE_MILLIS);
        discountSweep.play(discountedInCurrentRound(departing));
        revealRebuiltSchedule();
    }

    /**
     * The games the departing player had already played in the current round, which are now discounted.
     * Only these are struck through on screen, since the schedule returns to the current round.
     */
    private List<Game> discountedInCurrentRound(Player departing)
    {
        if(currentGame == null || currentGame.isPlayoff() || schedule.playoffsStarted() || !rightCenterVBox.isVisible())
            return List.of();
        List<Game> discounted = new ArrayList<>();
        for(Game game : schedule.getGamesInRound(schedule.getRoundIndex(currentGameIndex.get())))
            if(game.isDiscounted() && (game.getPlayerA() == departing || game.getPlayerB() == departing))
                discounted.add(game);
        return discounted;
    }

    /**
     * This function is called when the user commits a name to the name column in the players table
     * It updates their name in the table and cascades to update their name in the schedule and scoreboard as well
     * @param e The event that triggered the handler
     */
    @FXML
    private void onNameEditCommit(TableColumn.CellEditEvent<Player, String> e) 
    {
        Player player = e.getRowValue();
        String oldName = player.getName();
        player.setName(e.getNewValue());
        playersTableView.refresh();
        refreshBracketView();
        // An open bracket crossfades the name just like the schedule.
        if(bracketController != null) bracketController.renamed(oldName, player.getName());
        if(schedule == null || schedule.isEmpty())
            return;
        displayRound();
        // The table keeps its own editing look, while the schedule and scoreboard crossfade to the new name.
        textMotion.fadeText(scheduleListView, oldName, player.getName());
        if(!tournamentIsActive.get() || currentGame == null || !currentGame.isReady())
            return;
        if(player == playerA)
            player1ScoreLabel.setText(player.getName());
        else if(player == playerB)
            player2ScoreLabel.setText(player.getName());
        if(player == playerA || player == playerB)
            textMotion.fadeText(player == playerA ? player1ScoreLabel : player2ScoreLabel, oldName, player.getName());
    }


    /**
     * Starts pending playoff action or records the current game and advances the schedule
     * @param e The action-event that triggered the handler
     */ 
    @FXML
    private void endGame(ActionEvent e)
    {
        scoreboardTransition.finish();
        if(awaitingVictors() && !editingBracket && !isIntroPlaying())
        {
            awardVictors();
            return;
        }
        if(currentGame == null || editingBracket || isIntroPlaying())
            return;
        if(awaitingPlayoffs())
        {
            beginPlayoffs();
            return;
        }
        if(finalIntroPending())
        {
            startedPlacementGames.add(currentGame);
            playFinalIntro();
            return;
        }
        // Checks player scores
        int player1Score = player1Spinner.getValue();
        int player2Score = player2Spinner.getValue();
        // End Game stays disabled until the score can end the game, so this only guards against a stale press.
        if(!scoreCanEndGame())
            return;

        scheduleReveal.stop();
        var finishedGame = scoreboardTransition.capture(playerA.getColour(), playerB.getColour(),
            player1Score > player2Score);
        Map<Player, Integer> earlierPlacements = new IdentityHashMap<>();
        Map<Player, Boolean> earlierEliminated = new IdentityHashMap<>();
        for(Player player : players)
        {
            earlierPlacements.put(player, player.getPlacement());
            earlierEliminated.put(player, player.isEliminated());
        }
        // Decrements the counter
        // Only the counts this game changes spin. Setup, resets, and roster changes crossfade instead.
        textMotion.spinGameResult();
        numGamesRemaining--;
        numGamesRemainingLabel.setText(Integer.toString(numGamesRemaining));

        // Freezes qualifying stats and the table order once elimination games begin
        double reorderEnds = 0;
        if(!currentGame.isPlayoff())
        {
            List<Player> earlierOrder = new ArrayList<>(playersTableView.getItems());
            playerA.updateStats(player1Score, player2Score);
            playerB.updateStats(player2Score, player1Score);
            players.sort(null);
            playersTableView.getItems().setAll(players);
            playersTableView.refresh();
            Player winner = player1Score > player2Score ? playerA : playerB;
            Player loser = winner == playerA ? playerB : playerA;
            // Moves begin as the scoreboard unloads, after the winner's flare.
            reorderEnds = standingsReorder.play(earlierOrder, players, loser, winner, ScoreboardTransition.FLARE_MILLIS);
        }
        currentGame.finish(player1Score, player2Score);
        ButtonSounds.playGameEnded(endGameButton);
        if(currentGame.isPlayoff())
        {
            // Fades players only when they have no remaining games, including a possible third place match
            playerA.setEliminated(!schedule.hasRemainingPlayoffGame(playerA));
            playerB.setEliminated(!schedule.hasRemainingPlayoffGame(playerB));
            playersTableView.refresh();
        }
        updatePlacements();
        // The frozen playoff table is not in finishing order, so those changes happen together.
        standingAward.hold(standingChanges(earlierPlacements, earlierEliminated, !currentGame.isPlayoff()));
        scheduleListView.refresh();

        int completedRound = currentGame.isPlayoff() ? schedule.getRoundIndex(currentGameIndex.get()) : -1;
        orderUpcomingPlayoffRound();
        currentGameIndex.set(schedule.nextUnplayedIndex(currentGameIndex.get() + 1));
        currentGame = schedule.getGame(currentGameIndex.get());
        if(completedRound >= 0 && currentGame != null && currentGame.isPlayoff()
            && completedRound != schedule.getRoundIndex(currentGameIndex.get()))
        {
            double cutsceneAt = playAwardsBeforeCutscene(ScoreboardTransition.FLARE_MILLIS);
            scoreboardTransition.play(finishedGame, null, null, () -> {
                standingAward.finish();
                showPlayoffIntroAfterBracket(completedRound);
            }, cutsceneAt);
            return;
        }
        if(currentGame == null && awaitingVictors())
        {
            // The round robin is complete, but the tournament waits for Award Victors in case playoffs
            // or more games are wanted. The game leaves the scoreboard and the standings settle.
            clearScoreboard();
            updateTournamentControls();
            scoreboardTransition.play(finishedGame, null, null, null);
            standingAward.reveal(ScoreboardTransition.FLARE_MILLIS);
            return;
        }
        if(currentGame == null)
        {
            clearScoreboard();
            updateTournamentControls();
            // The final order settles first, then the standings climb from the bottom of the table.
            double cutsceneAt = Math.max(playAwardsBeforeCutscene(Math.max(ScoreboardTransition.FLARE_MILLIS, reorderEnds)),
                reorderEnds > 0 ? reorderEnds + AWARD_LANDING_MILLIS : 0);
            scoreboardTransition.play(finishedGame, null, null, () -> {
                standingsReorder.finish();
                standingAward.finish();
                showPodiumIntro();
            }, cutsceneAt);
            return;
        }
        loadCurrentGame();
        // Games waiting on a Start action leave the scoreboard empty, so nothing loads yet.
        boolean gameLoaded = scoreboardHasGame();
        scoreboardTransition.play(finishedGame, gameLoaded ? playerA.getColour() : null,
            gameLoaded ? playerB.getColour() : null, null);
        standingAward.reveal(ScoreboardTransition.FLARE_MILLIS);
    }


    // ===========================================================================================================================================
    // Internal controller methods
    // ===========================================================================================================================================
    

    /**
     * This function displays a single round to the screen 
     */
    private void displayRound()
    {
        if(schedule.isEmpty())
            return;
        scheduleDrag.interrupt();
        scheduleReveal.stop();
        scheduleSlide.stop();
        int roundIndex = roundsPagination.getCurrentPageIndex();
        if(roundIndex >= schedule.getNumRounds())
            return;
        // Moving between rounds of the same schedule slides the games. A new schedule has its own reveal.
        int roundStep = schedule == shownSchedule ? Integer.compare(roundIndex, shownRound) : 0;
        var leavingRound = roundStep == 0 ? null : scheduleSlide.capture();
        String previousTitle = roundTitleLabel.getText();
        roundTitleLabel.setText(schedule.getRoundName(roundIndex));
        // Paging forward slides the title in from the right, and paging back from the left.
        textMotion.slide(roundTitleLabel, previousTitle, Integer.compare(roundIndex, shownRound));
        shownRound = roundIndex;
        displayedRoundStart.set(schedule.getRoundStartIndex(roundIndex));
        scheduleListView.getItems().setAll(schedule.getGamesInRound(roundIndex));
        resizeSchedule();
        scheduleSlide.play(leavingRound, roundStep);
        shownSchedule = schedule;
    }

    /**
     * Orders the next playoff round by rest as soon as its players are known, before the schedule turns to it.
     * If that round is already on screen, the schedule and game log first go back to the round that has just
     * finished, so its games are never seen changing places.
     */
    private void orderUpcomingPlayoffRound()
    {
        int upcoming = schedule.getPlayoffRoundToOrder();
        if(upcoming < 0) return;
        if(roundsPagination.getCurrentPageIndex() == upcoming)
            roundsPagination.setCurrentPageIndex(upcoming - 1);
        if(historyView != null) historyView.leaveRound(upcoming);
        schedule.orderPlayoffRound(upcoming);
    }

    private void resizeSchedule()
    {
        scheduleReveal.resizeTo(MainControllerUtilities.getPreferredScheduleHeight(
            scheduleListView, rightVBox, rightTopVBox, roundsPagination, paginationVSpacer));
    }

     /**
     * This is a callback function to reorder a game in the schedule. It is called when the user drags and drops a game into a new position
     * @param oldIndex The old index of the game to be reordered
     * @param newIndex The new index of the game to be reordered
     */
    private void reorderGame(int oldIndex, int newIndex)
    {
        if(schedule.isEmpty() || editingBracket || openingIntro != null || playoffIntro != null)
            return;
        schedule.changeGameIndex(oldIndex, newIndex);
        // A dropped row is already in place, so redrawing would only disturb its settle.
        if(!scheduleListView.getItems().equals(schedule.getGamesInRound(roundsPagination.getCurrentPageIndex())))
            displayRound();
        if(historyView != null) historyView.refresh(schedule);
        if(!tournamentIsActive.get() || currentGame == null)
            return;
        Game nextGame = schedule.getGame(currentGameIndex.get());
        if(nextGame == currentGame)
            return;
        scoreboardTransition.finish();
        boolean hadGame = scoreboardHasGame();
        var replacedGame = hadGame ? scoreboardTransition.capture(playerA.getColour(), playerB.getColour()) : null;
        currentGame = nextGame;
        loadCurrentGame();
        boolean hasGame = scoreboardHasGame();
        if(hadGame)
            scoreboardTransition.play(replacedGame, hasGame ? playerA.getColour() : null,
                hasGame ? playerB.getColour() : null, null);
        else
            revealLoadedGame();
    }

    private boolean scoreboardHasGame()
    {
        return playerA != null && playerB != null && !player1ScoreLabel.getText().isEmpty();
    }

    /**
     * This function is called when the tournament starts. It puts the tournament into active mode
     */
    private void startTournament()
    {
        if(schedule.isEmpty())
            return;
        boolean bracketOnly = gamesEachSpinner.getValue() == 0;
        if(bracketOnly)
        {
            Alert alert = MainControllerUtilities.createSeedShuffleAlert();
            alert.initOwner(root.getScene().getWindow());
            Optional<ButtonType> result = ViewerPortal.showAndWait(alert);
            if(result.isEmpty() || result.get().getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE)
                return;
            // Takes the displayed player order as the starting seed order for either choice
            seedOrder.clear();
            seedOrder.addAll(playersTableView.getItems());
            if(result.get().getButtonData() == ButtonBar.ButtonData.YES)
            {
                // Shuffles seed assignments without changing the announced game order or bracket connections
                List<Player> shownOrder = new ArrayList<>(playersTableView.getItems());
                Collections.shuffle(seedOrder);
                players.clear();
                players.addAll(seedOrder);
                playersTableView.getItems().setAll(players);
                playersTableView.refresh();
                // Every row slides to its new seed at once, like a shuffled deck.
                standingsReorder.playTogether(shownOrder, players, 0);
            }
        }
        startedPlacementGames.clear();
        playerRowAnimation.clear();
        scheduleReveal.stop();
        tournamentIsActive.set(true);
        // A tick left behind by an option that is no longer offered ends with setup.
        thirdPlaceGameCheckBox.setSelected(schedule.getThirdPlaceGame() != null);
        victorsAwarded = false;
        standingsBaseline.clear();
        for(Player player : players) standingsBaseline.put(player, player.statistics());
        startEndTournamentButton.setText("End Tournament");
        gamesEachSpinner.setDisable(true);
        generateScheduleButton.setDisable(true);
        addPlayerButton.setDisable(false);
        // Restores player rows while preserving the displayed stats used for qualification
        for(Player player : seedOrder)
        {
            player.setEliminated(false);
            player.setPlacement(0);
        }
        currentGameIndex.set(0);
        currentGame = schedule.getGame(0);
        if(bracketOnly && currentGame == schedule.getChampionshipGame() && schedule.getNumGamesRemaining() == 1)
        {
            beginPlayoffs();
            return;
        }
        // The first playoff game uses seeded slots, including when other players received byes.
        // Resolve just this matchup for the ceremony. Assign the bracket when the ceremony ends.
        Player firstPlayer = bracketOnly ? seedOrder.get(currentGame.getSlotA().getSeed() - 1) : currentGame.getPlayerA();
        Player secondPlayer = bracketOnly ? seedOrder.get(currentGame.getSlotB().getSeed() - 1) : currentGame.getPlayerB();
        if(bracketOnly)
        {
            // The schedule, game log, and bracket show the seeded players first. The ceremony then
            // introduces the first game, and the playoff animation follows it.
            mainHBox.setDisable(true);
            openingLeadsToPlayoffIntro = true;
            lockPlayoffSeeds(() -> afterBracketAdvances(() -> playOpeningIntro(firstPlayer, secondPlayer)));
            return;
        }
        playOpeningIntro(firstPlayer, secondPlayer);
    }

    /**
     * This function is called when the tournament ends. It puts the tournament into setup or configuration mode
     */
    private void endTournament()
    {
        if(editingBracket)
            return;
        if(numGamesRemaining > 0)
        {
            Optional<ButtonType> result = ViewerPortal.showAndWait(MainControllerUtilities.createDecisionAlert(
                 Alert.AlertType.WARNING, "Warning", 
                "There are still games remaining", 
                "Are you sure you want to end the tournament?"));
            if (!result.isPresent() || result.get().getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE)
                return;
        }
        
        Alert alert = MainControllerUtilities.createClearKeepAlert(
                 Alert.AlertType.CONFIRMATION, "End Tournament", 
                "Player Stats", 
                "Would you like to clear the player stats?");
        Optional<ButtonType> result = ViewerPortal.showAndWait(alert);
        if (!result.isPresent() || result.get().getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE)
            return;
        ButtonType chosen = result.get();
        ButtonType clearButton = alert.getButtonTypes().get(0);
        // The popup has closed by now, so the pop plays as everything resets.
        ButtonSounds.playChangesApplied(root.getScene());
        // Everything that resets animates out together: the game leaves the scoreboard, its heading fades,
        // and eliminated or medalled rows sweep back to their own colour.
        standingAward.finish();
        ScoreboardTransition.FinishedGame leavingGame = scoreboardHasGame()
            ? scoreboardTransition.capture(playerA.getColour(), playerB.getColour()) : null;
        List<Player> restored = new ArrayList<>();
        for(Player player : players) if(player.isEliminated() || player.getPlacement() > 0) restored.add(player);
        standingAward.prepareRestore(restored);
        if(chosen == clearButton)
        {
            for(int i = 0; i < players.size(); i++)
            {
                players.get(i).clearStats();
            } 
            playersTableView.refresh();  
            
        } 
        tournamentIsActive.set(false);
        victorsAwarded = false;
        // Restores all player rows for setup regardless of whether stats are kept
        for(Player player : players)
        {
            player.setEliminated(false);
            player.setPlacement(0);
        }
        playersTableView.refresh();
        standingAward.playRestore();
        editingBracket = false;
        clearScoreboard();
        scoreboardTransition.play(leavingGame, null, null, null);
        startEndTournamentButton.setText("Start Tournament");
        // Setup starts over from the defaults for this roster, whatever the last tournament used.
        updatingPlayers = true;
        try
        {
            resetPlayoffSettings();
            if(players.size() >= 2)
            {
                gamesEachSpinner.getValueFactory().setValue(players.size() - 1);
                gamesEachSpinner.getEditor().setText(String.valueOf(players.size() - 1));
            }
        }
        finally { updatingPlayers = false; }
        clearSchedule();
    }

    /**
     * Prepares the scheduled game, keeping the scoreboard clear while a start action is pending
     */
    private void loadCurrentGame()
    {
        if(currentGame == null || openingIntro != null || playoffIntro != null)
            return;
        if(currentGame.isPlayoff() && !schedule.playoffsStarted())
        {
            if(gamesEachSpinner.getValue() > 0)
            {
                clearScoreboard();
                displayRound();
                updateTournamentControls();
                return;
            }
            // A bracket-only start reveals the seeds after its opening ceremony.
            beginPlayoffs();
            return;
        }
        if(!currentGame.isReady())
            return;
        PodiumIntro.preloadArtwork();
        int roundIndex = schedule.getRoundIndex(currentGameIndex.get());
        if(finalIntroPending())
            clearScoreboard();
        else
            populateScoreboard(roundIndex);
        roundsPagination.setCurrentPageIndex(roundIndex);
        displayRound();
        updateTournamentControls();
    }

    private void populateScoreboard(int roundIndex)
    {
        String roundHeading = getScoreboardRoundHeading(roundIndex);
        scoreboardRoundLabel.setText(roundHeading);
        scoreboardRoundBanner.pseudoClassStateChanged(PseudoClass.getPseudoClass("third-place"),
            currentGame.isThirdPlace());
        scoreboardRoundBanner.pseudoClassStateChanged(PseudoClass.getPseudoClass("championship"),
            currentGame == schedule.getChampionshipGame());
        playerA = currentGame.getPlayerA();
        playerB = currentGame.getPlayerB();
        player1ScoreLabel.setText(playerA.getName());
        player2ScoreLabel.setText(playerB.getName());
        player1ScoreLabel.setBackground(DynamicColouringUtilities.scoreCardBackground(playerA.getColour()));
        player2ScoreLabel.setBackground(DynamicColouringUtilities.scoreCardBackground(playerB.getColour()));
        player1Spinner.getValueFactory().setValue(0);
        player2Spinner.getValueFactory().setValue(0);
    }

    /** Gives the click feedback a frame while the arena finishes loading. */
    private void playOpeningIntro(Player firstPlayer, Player secondPlayer)
    {
        playCutscene(OpeningIntro::whenArenaReady, owner -> showOpeningIntro(owner, firstPlayer, secondPlayer));
    }

    /** Opens a ceremony after the click feedback has had a frame and its artwork is ready. */
    private void playCutscene(Consumer<Runnable> whenArtworkReady, Consumer<Window> show)
    {
        Scene scene = root.getScene();
        Window owner = scene.getWindow();
        if(cutscenePending || owner == null || !owner.isShowing()) return;
        cutscenePending = true;
        mainHBox.setDisable(true);
        PaddleCursor.afterContactFrame(scene, () -> whenArtworkReady.accept(() -> {
            cutscenePending = false;
            if(owner.isShowing()) show.accept(owner);
        }));
    }

    /** Opens the staged matchup once the backdrop and the initial click frame are ready. */
    private void showOpeningIntro(Window owner, Player firstPlayer, Player secondPlayer)
    {
        Stage popup = createIntroPopup(owner, "Opening Ceremony", 16.0 / 9, 1080, 0.82);
        OpeningIntro intro = new OpeningIntro(firstPlayer.getName(), secondPlayer.getName(), () -> {
            openingIntro = null;
            popup.hide();
            if(openingLeadsToPlayoffIntro)
            {
                openingLeadsToPlayoffIntro = false;
                if(owner.isShowing()) showPlayoffIntro(-1);
                else mainHBox.setDisable(false);
                return;
            }
            mainHBox.setDisable(false);
            if(owner.isShowing())
            {
                loadCurrentGame();
                revealLoadedGame();
                if(playoffIntro == null && !player1Spinner.isDisabled()) player1Spinner.requestFocus();
            }
        });
        Scene scene = new Scene(intro, popup.getWidth(), popup.getHeight(), Color.web("#08091d"));
        scene.getStylesheets().setAll(root.getStylesheets());
        popup.setScene(scene);
        popup.setOnHidden(event -> intro.dismiss());
        openingIntro = intro;
        clearScoreboard();
        updateTournamentControls();
        intro.show(popup);
    }

    /** Gives the Start Final click the same handoff as the opening ceremony. */
    private void playFinalIntro()
    {
        playCutscene(ChampionshipEntrance::whenArtworkReady, this::showFinalIntro);
    }

    /** Opens the championship entrance after its artwork and click feedback are ready. */
    private void showFinalIntro(Window owner)
    {
        Stage popup = createIntroPopup(owner, "Final", 16.0 / 9, 960, 0.72);
        FinalIntro intro = new FinalIntro(currentGame.getPlayerA().getName(), currentGame.getPlayerB().getName(), () -> {
            finalIntro = null;
            mainHBox.setDisable(false);
            popup.hide();
            if(owner.isShowing())
            {
                loadCurrentGame();
                revealLoadedGame();
                player1Spinner.requestFocus();
            }
        });
        Scene scene = new Scene(intro, popup.getWidth(), popup.getHeight(), Color.web("#050511"));
        scene.getStylesheets().setAll(root.getStylesheets());
        popup.setScene(scene);
        popup.setOnHidden(event -> intro.dismiss());
        finalIntro = intro;
        updateTournamentControls();
        intro.show(popup);
    }

    /**
     * Starts any new standings changes before a cutscene
     * @param startAt When the changes begin, measured from now
     * @return The time a following cutscene should wait for, or 0 when there is no change
     */
    private double playAwardsBeforeCutscene(double startAt)
    {
        if(!standingAward.isPlaying()) return 0;
        standingAward.reveal(startAt);
        return startAt + standingAward.durationMillis() + AWARD_LANDING_MILLIS;
    }

    /**
     * Finds the rows whose standing just changed
     * @param inSequence True to start each row after the one below it, climbing the table
     * @return Each changed player and when their row should start
     */
    private Map<Player, Double> standingChanges(Map<Player, Integer> earlierPlacements,
        Map<Player, Boolean> earlierEliminated, boolean inSequence)
    {
        Map<Player, Double> changes = new LinkedHashMap<>();
        int step = 0;
        for(int i = players.size() - 1; i >= 0; i--)
        {
            Player player = players.get(i);
            boolean awarded = player.getPlacement() > 0 && player.getPlacement() != earlierPlacements.getOrDefault(player, 0);
            boolean eliminated = player.getPlacement() == 0 && player.isEliminated() && !earlierEliminated.getOrDefault(player, false);
            if(awarded || eliminated)
                changes.put(player, inSequence ? step++ * StandingAward.SEQUENCE_STEP_MILLIS : 0.0);
        }
        return changes;
    }

    /** What the screen showed just before a change made in the middle of a tournament. */
    private record ChangeStart(ScoreboardTransition.FinishedGame game, Player first, Player second, List<Player> order,
        Map<Player, Integer> placements, Map<Player, Boolean> eliminated) {}

    /**
     * Notes how the scoreboard and standings look just before a player is added or removed mid-tournament,
     * or an edit is confirmed, so the change can animate the same way the end of a game does
     */
    private ChangeStart beginChange()
    {
        scoreboardTransition.finish();
        standingsReorder.finish();
        standingAward.finish();
        boolean hasGame = scoreboardHasGame();
        var game = hasGame ? scoreboardTransition.capture(playerA.getColour(), playerB.getColour()) : null;
        Map<Player, Integer> placements = new IdentityHashMap<>();
        Map<Player, Boolean> eliminated = new IdentityHashMap<>();
        for(Player player : players)
        {
            placements.put(player, player.getPlacement());
            eliminated.put(player, player.isEliminated());
        }
        return new ChangeStart(game, hasGame ? playerA : null, hasGame ? playerB : null,
            new ArrayList<>(playersTableView.getItems()), placements, eliminated);
    }

    /**
     * Plays everything the change altered: the standings glide to their new order, the scoreboard unloads
     * the old game and loads the new one, and any medals or eliminations animate. When the change has
     * finished the tournament, the podium follows, just as it does after the last game.
     * @param standingsDelay How long the standings wait before moving, such as for a departing row
     */
    private void finishChange(ChangeStart start, double standingsDelay)
    {
        glideStandings(start.order(), standingsDelay);
        standingAward.hold(standingChanges(start.placements(), start.eliminated(), true));
        boolean hasGame = scoreboardHasGame();
        boolean sameGame = hasGame && playerA == start.first() && playerB == start.second();
        boolean finished = tournamentIsActive.get() && currentGame == null && !schedule.isEmpty()
            && schedule.getNumGamesRemaining() == 0 && !awaitingVictors();
        if(finished)
        {
            double cutsceneAt = playAwardsBeforeCutscene(0);
            Runnable podium = () -> {
                standingsReorder.finish();
                standingAward.finish();
                showPodiumIntro();
            };
            if(start.game() != null) scoreboardTransition.play(start.game(), null, null, podium, cutsceneAt);
            else scoreboardTransition.waitThen(cutsceneAt, podium);
            return;
        }
        standingAward.reveal(0);
        if(sameGame) return;
        if(start.game() != null)
            scoreboardTransition.play(start.game(), hasGame ? playerA.getColour() : null,
                hasGame ? playerB.getColour() : null, null);
        else
            revealLoadedGame();
    }

    /**
     * Glides the standings from the order they were shown in to the order now on the table. A few rows
     * lift out one at a time as they do after a game, while a larger re-sort slides every row together.
     */
    private void glideStandings(List<Player> before, double delayMillis)
    {
        List<Player> after = new ArrayList<>(playersTableView.getItems());
        List<Player> from = new ArrayList<>(before);
        from.retainAll(after);
        List<Player> to = new ArrayList<>(after);
        to.retainAll(from);
        if(from.equals(to)) return;
        List<Player> movers = moversBetween(from, to);
        if(movers.size() <= 2) standingsReorder.play(from, to, movers, delayMillis);
        else standingsReorder.playTogether(from, to, delayMillis);
    }

    /** The fewest rows that need to move to turn one order into the other, in the order they arrive. */
    private static List<Player> moversBetween(List<Player> from, List<Player> to)
    {
        int count = from.size();
        int[] length = new int[count];
        int[] previous = new int[count];
        int best = -1;
        for(int i = 0; i < count; i++)
        {
            length[i] = 1;
            previous[i] = -1;
            for(int j = 0; j < i; j++)
                if(to.indexOf(from.get(j)) < to.indexOf(from.get(i)) && length[j] + 1 > length[i])
                {
                    length[i] = length[j] + 1;
                    previous[i] = j;
                }
            if(best < 0 || length[i] > length[best]) best = i;
        }
        Set<Player> staying = Collections.newSetFromMap(new IdentityHashMap<>());
        for(int i = best; i >= 0; i = previous[i]) staying.add(from.get(i));
        List<Player> movers = new ArrayList<>();
        for(Player player : to) if(!staying.contains(player)) movers.add(player);
        return movers;
    }

    /** Plays the load animation for a game that was placed on the scoreboard behind a cutscene. */
    private void revealLoadedGame()
    {
        if(isIntroPlaying() || !scoreboardHasGame())
            return;
        scoreboardTransition.playLoad(playerA.getColour(), playerB.getColour());
    }

    private boolean isIntroPlaying()
    {
        return cutscenePending || openingIntro != null || playoffIntro != null || finalIntro != null || podiumIntro != null;
    }

    /** Reveals the podium once the schedule and official placements are complete. */
    private void showPodiumIntro()
    {
        if(schedule.getNumGamesRemaining() != 0)
            return;
        var podium = players.stream()
            .filter(player -> player.getPlacement() >= 1 && player.getPlacement() <= 3)
            .sorted(Comparator.comparingInt(Player::getPlacement))
            .toList();
        if(podium.size() < 2 || podium.getFirst().getPlacement() != 1 || podium.get(1).getPlacement() != 2)
            return;

        var names = podium.stream().map(Player::getName).toList();
        playCutscene(PodiumIntro::whenArtworkReady, owner -> showPodiumIntro(owner, names));
    }

    /** Opens the podium after the standings and the click feedback have had time to play. */
    private void showPodiumIntro(Window owner, List<String> names)
    {
        Stage popup = createIntroPopup(owner, "Podium Ceremony", 16.0 / 9, 1130, 0.87);
        PodiumIntro intro = new PodiumIntro(names, () -> {
            podiumIntro = null;
            popup.hide();
            mainHBox.setDisable(false);
            if(owner.isShowing()) startEndTournamentButton.requestFocus();
        });
        Scene scene = new Scene(intro, popup.getWidth(), popup.getHeight(), Color.web("#050511"));
        scene.getStylesheets().setAll(root.getStylesheets());
        popup.setScene(scene);
        popup.setOnHidden(event -> intro.dismiss());
        podiumIntro = intro;
        intro.show(popup);
    }

    private Stage createIntroPopup(Window owner, String title, double aspectRatio, double widthLimit, double windowFraction)
    {
        double centerX = owner.getX() + owner.getWidth() / 2;
        double centerY = owner.getY() + owner.getHeight() / 2;
        var screens = Screen.getScreensForRectangle(centerX, centerY, 1, 1);
        Rectangle2D screen = (screens.isEmpty() ? Screen.getPrimary() : screens.getFirst()).getVisualBounds();
        double maxWidth = Math.min(owner.getWidth(), screen.getWidth()) * windowFraction;
        double maxHeight = Math.min(owner.getHeight(), screen.getHeight()) * windowFraction;
        double width = Math.min(widthLimit, Math.min(maxWidth, maxHeight * aspectRatio));
        double height = width / aspectRatio;

        Stage popup = new Stage(StageStyle.UNDECORATED);
        popup.initOwner(owner);
        popup.initModality(Modality.WINDOW_MODAL);
        popup.setTitle(title);
        popup.setResizable(false);
        popup.setWidth(width);
        popup.setHeight(height);
        popup.setX(Math.clamp(centerX - width / 2, screen.getMinX(), screen.getMaxX() - width));
        popup.setY(Math.clamp(centerY - height / 2, screen.getMinY(), screen.getMaxY() - height));
        popup.setOnCloseRequest(event -> event.consume());
        return popup;
    }

    private String getScoreboardRoundHeading(int roundIndex)
    {
        if(!currentGame.isPlayoff()) return "";
        if(currentGame.isThirdPlace()) return "Third Place";
        if(currentGame == schedule.getChampionshipGame()) return "Final";
        String roundName = schedule.getRoundName(roundIndex);
        return switch(roundName)
        {
            case "Quarterfinals", "Semifinals" -> roundName;
            default -> "Playoffs";
        };
    }

    private boolean awaitingPlayoffs()
    {
        return tournamentIsActive.get() && !schedule.playoffsStarted()
            && currentGame != null && currentGame.isPlayoff() && gamesEachSpinner.getValue() > 0;
    }

    private boolean finalIntroPending()
    {
        return tournamentIsActive.get() && schedule.playoffsStarted() && currentGame != null
            && currentGame.isReady() && !startedPlacementGames.contains(currentGame)
            && currentGame == schedule.getChampionshipGame();
    }

    private void beginPlayoffs()
    {
        lockPlayoffSeeds(() -> afterBracketAdvances(() -> showPlayoffIntro(-1)));
    }

    /**
     * Seeds the playoffs and shows them everywhere at once: the schedule, the game log, and an open
     * bracket. Anyone who did not qualify drains from the table, and then the next step runs.
     */
    private void lockPlayoffSeeds(Runnable then)
    {
        ChampionshipEntrance.preloadArtwork();
        standingAward.finish();
        ArrayList<Player> qualifiers = new ArrayList<>(gamesEachSpinner.getValue() == 0 ? seedOrder : players);
        Map<Player, Integer> earlierPlacements = new IdentityHashMap<>();
        Map<Player, Boolean> earlierEliminated = new IdentityHashMap<>();
        for(Player player : qualifiers)
        {
            earlierPlacements.put(player, player.getPlacement());
            earlierEliminated.put(player, player.isEliminated());
        }
        schedule.startPlayoffs(qualifiers);
        // The first round is ordered here, while the schedule still shows the round robin.
        orderUpcomingPlayoffRound();
        currentGame = schedule.getGame(currentGameIndex.get());
        // Anyone playing for third place still has a game, even without a playoff spot.
        for(Player player : qualifiers)
            player.setEliminated(!schedule.hasRemainingPlayoffGame(player));
        players.clear();
        players.addAll(qualifiers);
        // With 2 playoff spots and no third place game, the standings have already decided third.
        updatePlacements();
        // Refilled only when the order differs, so a seed shuffle still settling is not cut short.
        if(!playersTableView.getItems().equals(players)) playersTableView.getItems().setAll(players);
        playersTableView.refresh();
        playersAdvancingSpinner.setDisable(true);
        displayRound();
        refreshBracketView();
        Map<Player, Double> eliminated = standingChanges(earlierPlacements, earlierEliminated, true);
        if(eliminated.isEmpty())
        {
            then.run();
            return;
        }
        // Players with no games left drain, or take third, from the bottom of the table before the playoffs open.
        standingAward.hold(eliminated);
        double cutsceneAt = standingAward.durationMillis() + AWARD_LANDING_MILLIS;
        standingAward.reveal(0);
        scoreboardTransition.waitThen(cutsceneAt, () -> {
            standingAward.finish();
            then.run();
        });
    }

    /**
     * Lets an open bracket finish loading the players who have just advanced, then opens the round
     * animation. With the bracket closed, the round animation opens straight away.
     */
    private void showPlayoffIntroAfterBracket(int completedRound)
    {
        afterBracketAdvances(() -> showPlayoffIntro(completedRound));
    }

    /** Runs the next step once an open bracket has finished loading the players who have just advanced. */
    private void afterBracketAdvances(Runnable next)
    {
        refreshBracketView();
        // The standings settling into a new order, such as after a seed shuffle, also finish first.
        BooleanSupplier moving = () -> standingsReorder.isPlaying() || (bracketController != null && bracketStage != null
            && bracketStage.isShowing() && bracketController.isAdvancing());
        if(!moving.getAsBoolean())
        {
            next.run();
            return;
        }
        long giveUpAt = System.nanoTime() + 2_000_000_000L;
        new AnimationTimer()
        {
            @Override public void handle(long now)
            {
                if(moving.getAsBoolean() && now < giveUpAt) return;
                stop();
                next.run();
            }
        }.start();
    }

    /** Shows the completed round, or the opening seeds when no round has been played. */
    private void showPlayoffIntro(int completedRound)
    {
        Window owner = root.getScene().getWindow();
        // A bracket too large to show has no round animation; the next game simply loads in.
        if(!BracketController.isShowable(schedule))
        {
            playoffIntro = null;
            clearScoreboard();
            loadCurrentGame();
            mainHBox.setDisable(false);
            if(owner.isShowing())
            {
                revealLoadedGame();
                if(player1Spinner.isDisabled()) endGameButton.requestFocus();
                else player1Spinner.requestFocus();
            }
            return;
        }
        playCutscene(Runnable::run, readyOwner -> showPlayoffIntro(readyOwner, completedRound));
    }

    /** Builds the recap window once the initiating click can be seen. */
    private void showPlayoffIntro(Window owner, int completedRound)
    {
        Stage popup = createIntroPopup(owner, "Playoffs", 1280.0 / 900, 1320, 0.91);
        PlayoffIntro intro = new PlayoffIntro(schedule, completedRound, () -> {
            playoffIntro = null;
            popup.hide();
            loadCurrentGame();
            mainHBox.setDisable(false);
            if(owner.isShowing())
            {
                revealLoadedGame();
                if(player1Spinner.isDisabled()) endGameButton.requestFocus();
                else player1Spinner.requestFocus();
            }
        });
        Scene scene = new Scene(intro, popup.getWidth(), popup.getHeight(), Color.web("#050511"));
        scene.getStylesheets().setAll(root.getStylesheets());
        scene.getStylesheets().add(getClass().getResource("/css/bracket-view.css").toExternalForm());
        popup.setScene(scene);
        popup.setOnHidden(event -> intro.dismiss());

        playoffIntro = intro;
        clearScoreboard();
        int displayedRound = completedRound < 0 ? schedule.getRoundIndex(currentGameIndex.get()) : completedRound;
        roundsPagination.setCurrentPageIndex(displayedRound);
        displayRound();
        updateTournamentControls();
        intro.show(popup);
    }

    /**
     * This function clears the scoreboard when all the games are finished
     * It clears the names, resets and disables the spinners, and resets the colour of the labels back to default
     */
     private void clearScoreboard()
    {
        // The playoff heading fades away rather than vanishing, however the scoreboard comes to be cleared.
        if(!scoreboardRoundLabel.getText().isEmpty()) textMotion.fadeOut(scoreboardRoundBanner);
        playerA = null;
        playerB = null;
        scoreboardRoundLabel.setText("");
        player1ScoreLabel.setText("");
        player2ScoreLabel.setText("");
        player1ScoreLabel.setBackground(DynamicColouringUtilities.emptyScoreCardBackground());
        player2ScoreLabel.setBackground(DynamicColouringUtilities.emptyScoreCardBackground());
        player1Spinner.getValueFactory().setValue(0);
        player2Spinner.getValueFactory().setValue(0);  
        endGameAvailable = false;
        endGameButton.setDisable(true);
        endGameButton.setText("End Game");
        player1Spinner.setDisable(true);
        player2Spinner.setDisable(true);   
        scoreToWinTextField.setDisable(true);
    }

    /**
    * This function clears the existing schedule when setup parameters or players change
    * It resets the schedule display and disables starting the tournament until a new schedule is generated
    */
    private void clearSchedule()
    {
        if(tournamentIsActive.get())
            return;
        scheduleDrag.interrupt();
        if(!schedule.isEmpty() && rightCenterVBox.isVisible()) scheduleReveal.playClear();
        // An open game log clears alongside the schedule.
        if(!schedule.isEmpty() && historyView != null && historyStage.isShowing()) historyView.clear();
        schedule = new Schedule();
        currentGame = null;
        currentGameIndex.set(0);
        refreshSchedule();
    }

    /** Updates the schedule-edit draft; Confirm applies the whole draft together. */
    private void showGamesEachAdjustment()
    {
        if(!tournamentIsActive.get() || !editingBracket || playerEntryClosed()) return;
        if(player1Spinner.getValue() != 0 || player2Spinner.getValue() != 0)
        {
            Alert warning = MainControllerUtilities.createBasicAlert(Alert.AlertType.WARNING, "Warning", null,
                "Cannot adjust games each while there is an active game score");
            warning.getButtonTypes().setAll(new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE));
            warning.initOwner(root.getScene().getWindow());
            ViewerPortal.showAndWait(warning);
            return;
        }
        var options = new ScheduleFeasibility(players, schedule).nearestOptions(gamesEachSpinner.getValue());
        int playoffGames = 0;
        for(Schedule.Round round : schedule.getPlayoffRounds()) playoffGames += round.getGames().size();
        AddPlayerDialog dialog = new AddPlayerDialog(options, gamesEachSpinner.getValue(), players.size(),
            playoffGames, schedule.getCountedGamesPlayed(), "Adjust Games Each");
        Window owner = root.getScene().getWindow();
        dialog.initOwner(owner);
        // Help opens on the Round Robin page, already down at the section on changing Games Each.
        dialog.setInfoAction("adjustGamesEachInfoButton", "About changing Games Each", dialogWindow -> {
            HelpDatapad.close(owner);
            HelpDatapad.show(dialogWindow, HelpDatapad.Topic.ROUND_ROBIN, "Changing Games Each");
        });
        Optional<Integer> selected = ViewerPortal.showAndWait(dialog);
        if(selected.isEmpty()) return;
        updatingPlayers = true;
        try
        {
            gamesEachSpinner.getValueFactory().setValue(selected.get());
        }
        finally { updatingPlayers = false; }
        lengthRegenerationPending = true; // Same explicitly requests regeneration, too.
        updateTournamentControls();
    }

    /** Pauses play for bracket editing and applies the new bracket on confirmation. */
    private void editBracket()
    {
        // Covers both a started bracket and a round robin with no playoffs that has finished.
        if(playerEntryClosed())
            return;
        scheduleReveal.stop();
        if(!editingBracket)
        {
            editingBracket = true;
            lengthRegenerationPending = false;
            updateTournamentControls();
            return;
        }
        boolean regenerated = lengthRegenerationPending;
        int advancing = playersAdvancingSpinner.getValue();
        boolean thirdPlace = thirdPlaceGameChosen();
        boolean bracketChanged = advancing != schedule.getPlayoffPlayerCount()
            || thirdPlace != (schedule.getThirdPlaceGame() != null);
        // A confirmed change is acknowledged with a soft pop before anything else moves.
        ButtonSounds.Cue confirmed = regenerated || bracketChanged ? ButtonSounds.playChangesApplied(root.getScene()) : null;
        ChangeStart start = beginChange();
        Schedule edited = regenerated
            ? ScheduleRebuilder.rebuild(players, schedule, gamesEachSpinner.getValue()) : schedule;
        int nextGameIndex = regenerated ? edited.nextUnplayedIndex(0) : currentGameIndex.get();
        if(regenerated || bracketChanged) showRoundRobinBeforeEdit(edited, nextGameIndex);
        edited.setPlayoffs(advancing, thirdPlace);
        thirdPlaceGameCheckBox.setSelected(thirdPlace);
        schedule = edited;
        editingBracket = false;
        lengthRegenerationPending = false;
        if(regenerated)
        {
            currentGameIndex.set(nextGameIndex);
            currentGame = schedule.getGame(currentGameIndex.get());
            clearScoreboard();
        }
        updatePlacements();
        refreshSchedule();
        // A waiting playoff game may have been replaced or removed by this edit.
        if(regenerated || currentGame == null || (!schedule.playoffsStarted() && currentGame.isPlayoff()))
        {
            currentGameIndex.set(schedule.nextUnplayedIndex(0));
            currentGame = schedule.getGame(currentGameIndex.get());
            if(currentGame != null)
                loadCurrentGame();
            else
                clearScoreboard();
        }
        updateTournamentControls();
        finishChange(start, 0);
        if(regenerated)
        {
            // The schedule sound queues behind the pop, and the new games stay hidden until it ends.
            ButtonSounds.playScheduleGenerated(generateScheduleButton);
            revealRebuiltSchedule(confirmed == null ? null : confirmed::isFinished);
        }
    }

    private void showRoundRobinBeforeEdit(Schedule confirmed, int upcomingIndex)
    {
        int lastExistingRound = schedule.getRoundRobinRounds().size() - 1;
        Game upcoming = confirmed.getGame(upcomingIndex);
        int round = upcoming != null && !upcoming.isPlayoff()
            ? confirmed.getRoundIndex(upcomingIndex) : confirmed.getRoundRobinRounds().size() - 1;
        // Leave the playoff page before replacing its contents or changing the page count.
        // If a rebuild adds a new round robin, loadCurrentGame will select it after refresh.
        if(lastExistingRound >= 0 && round >= 0)
            roundsPagination.setCurrentPageIndex(Math.min(round, lastExistingRound));
    }

    /** Reveals the pending part of the round that will resume after a rebuild. */
    private void revealRebuiltSchedule()
    {
        revealRebuiltSchedule(null);
    }

    /**
     * Brings the schedule back to the current round and reveals its unfinished games
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    private void revealRebuiltSchedule(BooleanSupplier ready)
    {
        if(currentGame == null || currentGame.isPlayoff() || schedule.playoffsStarted()) return;
        int gameIndex = currentGameIndex.get();
        int round = schedule.getRoundIndex(gameIndex);
        int firstPending = gameIndex - schedule.getRoundStartIndex(round);
        // An open game log reveals the same games alongside the schedule.
        if(historyView != null && historyStage.isShowing()) historyView.reveal(round, firstPending, ready);
        if(!rightCenterVBox.isVisible()) return;
        roundsPagination.setCurrentPageIndex(round);
        scheduleReveal.playRemaining(firstPending, ready);
    }

    /**
     * This function keeps setup, bracket editing, and scoring controls consistent with the tournament stage
     * It pauses interactions during bracket edits without resetting the current game or its scores
     */
    private void updateTournamentControls()
    {
        updateGamesEachStep();
        boolean active = tournamentIsActive.get();
        playersTableView.pseudoClassStateChanged(PseudoClass.getPseudoClass("stats-frozen"), schedule.playoffsStarted());
        boolean waitingForPlayoffs = awaitingPlayoffs();
        boolean finalPending = finalIntroPending();
        boolean victorsPending = awaitingVictors();
        boolean showingCeremony = openingIntro != null || playoffIntro != null || finalIntro != null;
        boolean waiting = waitingForPlayoffs || finalPending || victorsPending || showingCeremony;
        boolean playing = active && currentGame != null && currentGame.isReady() && !editingBracket && !waiting;
        gamesEachSpinner.setDisable(players.size() < 2 || (active && (!editingBracket || playerEntryClosed())));
        playersAdvancingSpinner.setDisable(players.size() < 2 || (active && !editingBracket));
        boolean thirdPlaceEditable = thirdPlaceGameOffered() && (!active || editingBracket);
        VisibilityFade.show(thirdPlaceGameCheckBox, thirdPlaceEditable);
        thirdPlaceGameCheckBox.setDisable(!thirdPlaceEditable);
        addPlayerButton.setDisable(active && (editingBracket || playerEntryClosed()));
        viewGameHistoryButton.setDisable(schedule.isEmpty());
        removePlayerButton.setDisable(playersTableView.getSelectionModel().getSelectedItem() == null
            || (active && (editingBracket || players.size() <= 2 || playerEntryClosed())));
        startEndTournamentButton.setDisable(editingBracket || (!active && schedule.isEmpty()));
        endGameButton.setText(finalPending ? "Start Final" : waitingForPlayoffs ? "Start Playoffs"
            : victorsPending ? "Award Victors" : "End Game");
        // Award Victors is a step the players take, styled like Start Playoffs.
        endGameButton.pseudoClassStateChanged(PseudoClass.getPseudoClass("awaiting-playoffs"),
            waitingForPlayoffs || victorsPending);
        endGameAvailable = !showingCeremony && (playing || (waiting && !editingBracket));
        endGameNeedsScore = playing;
        updateEndGameButton();
        player1Spinner.setDisable(!playing);
        player2Spinner.setDisable(!playing);
        scoreToWinTextField.setDisable(active && (currentGame == null || waiting));
        // Clears reorder mode and its highlight when no schedule remains
        if(schedule.isEmpty())
            editScheduleToggle.setSelected(false);
        boolean reorderLocked = editingBracket || schedule.isEmpty();
        editScheduleToggle.setDisable(reorderLocked);
        int playoffPlayers = schedule.getPlayoffPlayerCount();
        boolean tooLarge = playoffPlayers > BracketController.MAX_PLAYERS && !BracketController.isShowable(schedule);
        viewBracketButton.setDisable(playoffPlayers < 2 || tooLarge);
        viewBracketButton.getTooltip().setText(tooLarge ? BracketController.LIMIT_MESSAGE : "View Bracket");
        refreshBracketView();
        // Not isDisabled(), which is also true while a cutscene disables the window and would leave dragging off after it.
        dragDropEnabled.set(!reorderLocked && editScheduleToggle.isSelected());
        playersTableView.setEditable(!editingBracket && !showingCeremony);
        updateScheduleActions();
    }

    /** Whether the current settings can include a third place game. */
    private boolean thirdPlaceGameOffered()
    {
        return Schedule.offersThirdPlaceGame(playersAdvancingSpinner.getValue(), players.size());
    }

    /**
     * Whether the third place game will be played. The box keeps its tick while hidden, so stepping past a
     * number of spots that has no third place game does not lose the choice.
     */
    private boolean thirdPlaceGameChosen()
    {
        return thirdPlaceGameOffered() && thirdPlaceGameCheckBox.isSelected();
    }

    private void updateScheduleActions()
    {
        boolean revealing = scheduleReveal.isPlaying();
        roundsPagination.setDisable(schedule.isEmpty() || revealing);
        if(tournamentIsActive.get())
        {
            generateScheduleButton.setText(editingBracket ? "Confirm" : "Modify");
            // A finished tournament, with or without playoffs, can no longer be modified.
            generateScheduleButton.setDisable(playerEntryClosed());
            return;
        }
        generateScheduleButton.setText(schedule.isEmpty() ? "Generate" : "Regenerate");
        boolean disable = (revealing && !scheduleReveal.isClearing()) || players.size() < 2 ||
            (gamesEachSpinner.getValue() == 0 && playersAdvancingSpinner.getValue() == 0);
        if(disable && generateScheduleButton.isFocused() && !generateScheduleButton.isDisabled())
        {
            // A disabled button hands focus to the next control, the game log, which would suggest opening it.
            // Rest focus on the screen while the schedule reveals, then hand it back.
            root.requestFocus();
            generateFocusResting = true;
        }
        generateScheduleButton.setDisable(disable);
        if(!disable && generateFocusResting)
        {
            generateFocusResting = false;
            if(root.isFocused()) generateScheduleButton.requestFocus();
        }
    }

    /**
     * This function refreshes round navigation and the remaining games counter
     */
    private void refreshSchedule()
    {
        scheduleDrag.interrupt();
        int page = roundsPagination.getCurrentPageIndex();
        numGamesRemaining = schedule.getNumGamesRemaining();
        numGamesRemainingLabel.setText(Integer.toString(numGamesRemaining));
        PageMarker.setPageCount(roundsPagination, Math.max(1, schedule.getNumRounds()), textMotion);
        roundsPagination.setCurrentPageIndex(Math.min(page, Math.max(0, schedule.getNumRounds() - 1)));
        if(!tournamentIsActive.get())
            startEndTournamentButton.setDisable(schedule.isEmpty());
        updateTournamentControls();
        if(schedule.isEmpty())
        {
            // The round title fades away with the schedule's own clearing sweep.
            if(!roundTitleLabel.getText().isEmpty()) textMotion.fadeOut(roundTitleLabel);
            roundTitleLabel.setText("");
            // The model is empty. Keep the outgoing rows laid out until their sweep has finished.
            if(!scheduleReveal.isClearing())
            {
                scheduleListView.getItems().clear();
                resizeSchedule();
            }
            return;
        }
        displayRound();
    }

    /**
     * This function keeps an existing bracket window synchronized with schedule and player changes
     */
    private void refreshBracketView()
    {
        if(historyView != null) historyView.refresh(schedule);
        if(bracketController == null)
            return;
        bracketController.refreshBracket(schedule);
    }

    /** Blocks roster changes before opening any length selection or changing tournament state. */
    private boolean blockPlayerChangeForActiveScore()
    {
        if(!tournamentIsActive.get() || currentGame == null
            || (player1Spinner.getValue() == 0 && player2Spinner.getValue() == 0)) return false;
        Alert warning = MainControllerUtilities.createBasicAlert(Alert.AlertType.WARNING, "Warning", null,
            "Cannot add or remove player while there is an active game score");
        warning.getButtonTypes().setAll(new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE));
        warning.initOwner(root.getScene().getWindow());
        ViewerPortal.showAndWait(warning);
        return true;
    }

    /**
     * Closes entry and schedule changes when playoffs start, or once the victors of a tournament with no
     * playoffs have been awarded
     */
    private boolean playerEntryClosed()
    {
        return schedule.playoffsStarted() || (!schedule.isEmpty() && !schedule.hasPlayoffs()
            && schedule.getNumGamesRemaining() == 0 && victorsAwarded);
    }

    /** Whether a round robin with no playoffs has played every game and is waiting for Award Victors. */
    private boolean awaitingVictors()
    {
        return tournamentIsActive.get() && !victorsAwarded && !schedule.isEmpty() && !schedule.hasPlayoffs()
            && schedule.getNumGamesRemaining() == 0;
    }

    /**
     * Ends a tournament with no playoffs: the top three take their places with the usual climbing award,
     * then the podium opens. Nothing can be changed afterwards.
     */
    private void awardVictors()
    {
        standingsReorder.finish();
        standingAward.finish();
        Map<Player, Integer> earlierPlacements = new IdentityHashMap<>();
        Map<Player, Boolean> earlierEliminated = new IdentityHashMap<>();
        for(Player player : players)
        {
            earlierPlacements.put(player, player.getPlacement());
            earlierEliminated.put(player, player.isEliminated());
        }
        victorsAwarded = true;
        updatePlacements();
        standingAward.hold(standingChanges(earlierPlacements, earlierEliminated, true));
        updateTournamentControls();
        ButtonSounds.playChangesApplied(root.getScene());
        double cutsceneAt = playAwardsBeforeCutscene(0);
        scoreboardTransition.waitThen(cutsceneAt, () -> {
            standingAward.finish();
            showPodiumIntro();
        });
    }

    /**
     * This function awards podium places only when their deciding results are known
     * It leaves the qualifying order and each player's original colour unchanged
     */
    private void updatePlacements()
    {
        standingAward.finish();
        for(Player player : players)
            player.setPlacement(0);
        if(schedule.hasPlayoffs())
        {
            Game championship = schedule.getChampionshipGame();
            if(championship.getWinner() != null)
            {
                championship.getWinner().setPlacement(1);
                getLosingPlayer(championship).setPlacement(2);
            }
            Game bronze = schedule.getThirdPlaceGame();
            if(bronze != null && bronze.getWinner() != null)
                bronze.getWinner().setPlacement(3);
            else if(schedule.getThirdFromStandings() != null)
                schedule.getThirdFromStandings().setPlacement(3);
            else if(bronze == null && schedule.getPlayoffPlayerCount() == 3)
            {
                Game opening = schedule.getPlayoffRounds().get(0).getGames().get(0);
                if(opening.getWinner() != null)
                    getLosingPlayer(opening).setPlacement(3);
            }
        }
        else if(!schedule.isEmpty() && schedule.getNumGamesRemaining() == 0 && victorsAwarded)
        {
            // Uses the displayed round robin standings and leaves exact tie handling unchanged
            for(Player player : players)
                player.setEliminated(true);
            for(int i = 0; i < Math.min(3, players.size()); i++)
                players.get(i).setPlacement(i + 1);
        }
        playersTableView.refresh();
    }

    /**
     * Gets the other player after a game's winner has been recorded
     * @param game A completed game
     * @return The player who lost
     */
    private Player getLosingPlayer(Game game)
    {
        return game.getWinner() == game.getPlayerA() ? game.getPlayerB() : game.getPlayerA();
    }
      
}
