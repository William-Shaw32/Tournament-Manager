package ui.main;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import model.Tournament;
import ui.cutscene.CutscenePlayer;
import ui.motion.TextMotion;
import ui.schedule.SchedulePanel;
import ui.schedule.ScheduleSettings;
import ui.scoreboard.ScoreboardPanel;
import ui.standings.StandingsPanel;
import ui.update.UpdateButton;
import update.Updater;

/**
 * Puts the main screen together. Each panel reports what the user does, and this sends it to whichever class
 * handles it: {@link RosterEditor}, {@link ScheduleEditor}, {@link LineupEditor}, or {@link TournamentFlow}.
 */
public final class MainController
{
    @FXML private StackPane root;
    @FXML private HBox panels;
    @FXML private UpdateButton updateButton;
    // Each included layout supplies its own controller.
    @FXML private StandingsPanel standingsController;
    @FXML private ScoreboardPanel scoreboardController;
    @FXML private SchedulePanel scheduleController;

    private final Tournament tournament = new Tournament();
    private final Updater updater;
    private final Runnable closeApp;
    private TournamentScreen screen;
    private TournamentFlow flow;
    private RosterEditor roster;
    private ScheduleEditor scheduleEditor;
    private LineupEditor lineup;

    /** Creates the screen for the app itself. */
    public MainController() { this(Updater.forThisCopy(), Platform::exit); }

    /**
     * Creates a screen with its own source of updates
     * @param closeApp Closes the app once an update is ready to replace it
     */
    MainController(Updater updater, Runnable closeApp)
    {
        this.updater = updater;
        this.closeApp = closeApp;
    }

    /** Creates the parts of the app and gives each the others it works with. */
    @FXML private void initialize()
    {
        CutscenePlayer.preloadForLaunch();
        // Clicking an empty part of the screen rests focus on it.
        root.setFocusTraversable(true);
        root.setPickOnBounds(true);
        connectPanels();
        // Created last so that moving text is drawn over every other animation.
        TextMotion textMotion = new TextMotion(root);
        standingsController.animateText(textMotion);
        scoreboardController.animateText(textMotion);
        scheduleController.animateText(textMotion);

        screen = new TournamentScreen(tournament, root, standingsController, scoreboardController,
            scheduleController, new CutscenePlayer(root, panels), textMotion);
        UpdateFlow updates = new UpdateFlow(tournament, screen, updateButton, updater, closeApp);
        flow = new TournamentFlow(tournament, screen, updates);
        roster = new RosterEditor(tournament, screen, flow);
        scheduleEditor = new ScheduleEditor(tournament, screen, flow);
        lineup = new LineupEditor(tournament, screen);
        updates.check();
    }

    /** Nothing here runs until the screen is in use, by which time everything it calls has been created. */
    private void connectPanels()
    {
        scheduleController.getSettings().connect(root, tournament, new ScheduleSettings.Actions(
            () -> scheduleEditor.generateOrEdit(),
            () -> scheduleEditor.settingChanged(),
            () -> scheduleEditor.adjustGamesEach()));
        scheduleController.connect(root, tournament, new SchedulePanel.Actions(
            () -> screen.gameLog().open(screen.window()),
            () -> screen.bracket().open(screen.window()),
            (oldIndex, newIndex) -> flow.moveGame(oldIndex, newIndex),
            () -> screen.refreshRevealControls()),
            scoreboardController::hasScore, standingsController::isRowAnimating);
        scoreboardController.connect(root, tournament, new ScoreboardPanel.Actions(
            () -> flow.endGame(),
            () -> flow.startOrEnd()));
        standingsController.connect(root, tournament, new StandingsPanel.Actions(
            () -> roster.add(),
            player -> roster.remove(player),
            (player, name) -> roster.rename(player, name),
            () -> screen.refreshControls(),
            player -> lineup.toggle(player)), scoreboardController::isMoving);
        scoreboardController.keepButtonsClearOf(standingsController.tagsShowingProperty(),
            standingsController.tagsRightEdgeProperty());
    }
}
