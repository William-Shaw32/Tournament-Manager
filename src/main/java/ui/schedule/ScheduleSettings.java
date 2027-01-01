package ui.schedule;

import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import model.Schedule;
import model.Tournament;
import ui.help.HelpDatapad;
import ui.help.HelpTopic;
import ui.input.PlayoffSpotsFactory;
import ui.motion.SpinnerMotion;
import ui.motion.TextMotion;
import ui.motion.VisibilityFade;
import ui.sound.ButtonSounds;

/**
 * The settings a schedule is generated from: games each, playoff spots, and the third place game. During a
 * tournament they show what is being played, and can be changed only while the schedule is being edited.
 */
public final class ScheduleSettings
{
    /**
     * What the settings ask for when they are used
     * @param generate Generates a schedule, or starts or confirms an edit during a tournament
     * @param changed A setting that decides the schedule was changed
     * @param adjustGamesEach Asks for a new length, since only some of them suit a tournament under way
     */
    public record Actions(Runnable generate, Runnable changed, Runnable adjustGamesEach) {}

    @FXML private Spinner<Integer> gamesEachSpinner;
    @FXML private Spinner<Integer> playersAdvancingSpinner;
    @FXML private CheckBox thirdPlaceGameCheckBox;
    @FXML private Button generateScheduleButton;

    private Parent root;
    private Tournament tournament;
    private Actions actions;
    /** Whether the app is changing the settings itself, rather than the user. */
    private boolean updating;
    /** Whether Generate gave up focus while it was disabled for the reveal, to take it back afterwards. */
    private boolean generateFocusResting;

    /** Sets the settings up as they look before there are any players. */
    @FXML private void initialize()
    {
        gamesEachSpinner.setValueFactory(
            new SpinnerValueFactory.IntegerSpinnerValueFactory(0, Integer.MAX_VALUE, 0));
        playersAdvancingSpinner.setValueFactory(new PlayoffSpotsFactory());
        // Both stay empty until there are enough players to schedule.
        gamesEachSpinner.getEditor().clear();
        playersAdvancingSpinner.getEditor().clear();
        gamesEachSpinner.setDisable(true);
        playersAdvancingSpinner.setDisable(true);
        generateScheduleButton.setDisable(true);
        SpinnerMotion.install(gamesEachSpinner);
        SpinnerMotion.install(playersAdvancingSpinner);
        openChoicesInsteadOfStepping();
    }

    /** Joins the settings to the rest of the screen. */
    public void connect(Parent root, Tournament tournament, Actions actions)
    {
        this.root = root;
        this.tournament = tournament;
        this.actions = actions;
        gamesEachSpinner.valueProperty().addListener((property, before, after) -> {
            if(!updating && !tournament.isActive()) actions.changed().run();
        });
        // Playoff spots also decide whether a third place game is offered while editing, and who is in.
        playersAdvancingSpinner.valueProperty().addListener((property, before, after) -> {
            if(!updating) actions.changed().run();
        });
        thirdPlaceGameCheckBox.selectedProperty().addListener((property, before, after) -> {
            if(!updating) actions.changed().run();
        });
    }

    public void animateText(TextMotion textMotion) { textMotion.installFade(generateScheduleButton); }

    /** During a tournament, games each opens the lengths that are possible instead of stepping through them. */
    private void openChoicesInsteadOfStepping()
    {
        gamesEachSpinner.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(!tournament.isActive()) return;
            event.consume();
            actions.adjustGamesEach().run();
        });
        gamesEachSpinner.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if(!tournament.isActive()) return;
            switch(event.getCode())
            {
                case UP, DOWN, PAGE_UP, PAGE_DOWN, HOME, END, ENTER, SPACE -> {
                    event.consume();
                    actions.adjustGamesEach().run();
                }
                default -> { }
            }
        });
        gamesEachSpinner.addEventFilter(ScrollEvent.SCROLL, event -> {
            if(tournament.isActive()) event.consume();
        });
    }

    @FXML private void generateSchedule() { actions.generate().run(); }

    @FXML private void viewGamesEachHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpTopic.ROUND_ROBIN);
    }

    @FXML private void viewPlayoffSpotsHelp()
    {
        HelpDatapad.show(root.getScene().getWindow(), HelpTopic.PLAYOFFS);
    }

    // ===== Values =====

    public int getGamesEach() { return gamesEachSpinner.getValue(); }

    public int getPlayoffSpots() { return playersAdvancingSpinner.getValue(); }

    /**
     * Whether the third place game will be played. The box keeps its tick while hidden, so stepping past a
     * number of spots that has no third place game does not lose the choice.
     */
    public boolean isThirdPlaceGameChosen() { return isThirdPlaceGameOffered() && thirdPlaceGameCheckBox.isSelected(); }

    private boolean isThirdPlaceGameOffered() { return tournament.offersThirdPlaceGame(getPlayoffSpots()); }

    public void setGamesEach(int gamesEach)
    {
        quietly(() -> gamesEachSpinner.getValueFactory().setValue(gamesEach));
    }

    public void setThirdPlaceGame(boolean chosen)
    {
        quietly(() -> thirdPlaceGameCheckBox.setSelected(chosen));
    }

    /**
     * Starts the settings over after the roster changes during setup: a full round robin, no playoffs, and
     * no third place game
     * @param previousPlayers How many players there were before
     */
    public void followRoster(int previousPlayers)
    {
        quietly(() -> {
            clearPlayoffs();
            fitPlayoffSpots();
            int players = tournament.getPlayers().size();
            boolean schedulable = players >= 2;
            if(!schedulable && gamesEachSpinner.isDisabled()) return;
            updateGamesEachStep();
            // It spins when it was already following the roster, and crossfades when it returns from a value
            // the user chose.
            if(Objects.equals(gamesEachSpinner.getValue(), previousPlayers - 1))
                SpinnerMotion.spin(gamesEachSpinner, this::showFullRoundRobin);
            else showFullRoundRobin();
            gamesEachSpinner.setDisable(!schedulable);
            generateScheduleButton.setDisable(!schedulable);
            if(!schedulable) gamesEachSpinner.getEditor().clear();
        });
    }

    /** Starts the settings over for the same roster, once a tournament has ended. */
    public void resetForSetup()
    {
        quietly(() -> {
            clearPlayoffs();
            if(tournament.getPlayers().size() >= 2) showFullRoundRobin();
        });
    }

    /** Matches the settings to the schedule being played, after the roster or the playoffs change. */
    public void showPlayed(int gamesEach)
    {
        Schedule schedule = tournament.getSchedule();
        quietly(() -> {
            gamesEachSpinner.getValueFactory().setValue(gamesEach);
            fitPlayoffSpots();
            playersAdvancingSpinner.getValueFactory().setValue(schedule.getPlayoffPlayerCount());
            thirdPlaceGameCheckBox.setSelected(schedule.getThirdPlaceGame() != null);
        });
    }

    private void quietly(Runnable change)
    {
        updating = true;
        try { change.run(); }
        finally { updating = false; }
    }

    private void clearPlayoffs()
    {
        playersAdvancingSpinner.getValueFactory().setValue(0);
        thirdPlaceGameCheckBox.setSelected(false);
    }

    private void showFullRoundRobin()
    {
        int gamesEach = tournament.getPlayers().size() - 1;
        gamesEachSpinner.getValueFactory().setValue(gamesEach);
        gamesEachSpinner.getEditor().setText(String.valueOf(gamesEach));
    }

    /** Limits playoff spots to the roster, leaving them empty when there is no one to play. */
    private void fitPlayoffSpots()
    {
        int players = tournament.getPlayers().size();
        var spots = (SpinnerValueFactory.IntegerSpinnerValueFactory)playersAdvancingSpinner.getValueFactory();
        playersAdvancingSpinner.setDisable(players < 2);
        spots.setMax(players);
        if(players < 2)
        {
            spots.setValue(0);
            playersAdvancingSpinner.getEditor().clear();
        }
        else playersAdvancingSpinner.getEditor().setText(String.valueOf(spots.getValue()));
    }

    /**
     * An odd number of players can only each play an even number of games, so games each steps by two
     * for an odd roster. Following the roster always lands on an even length, so stepping stays even.
     */
    private void updateGamesEachStep()
    {
        var gamesEach = (SpinnerValueFactory.IntegerSpinnerValueFactory)gamesEachSpinner.getValueFactory();
        gamesEach.setAmountToStepBy(tournament.getPlayers().size() % 2 == 1 ? 2 : 1);
    }

    // ===== Controls =====

    /**
     * Keeps the settings consistent with the stage of the tournament
     * @param editing Whether play is paused to edit the schedule
     * @param locked Whether nothing may change because the app is about to restart into an update
     */
    void refresh(boolean editing, boolean locked)
    {
        updateGamesEachStep();
        boolean active = tournament.isActive();
        boolean schedulable = !locked && tournament.getPlayers().size() >= 2;
        gamesEachSpinner.setDisable(!schedulable || (active && (!editing || tournament.isEntryClosed())));
        playersAdvancingSpinner.setDisable(!schedulable || (active && !editing));
        boolean thirdPlaceEditable = isThirdPlaceGameOffered() && (!active || editing);
        VisibilityFade.show(thirdPlaceGameCheckBox, thirdPlaceEditable);
        thirdPlaceGameCheckBox.setDisable(locked || !thirdPlaceEditable);
    }

    /**
     * Keeps the generate button consistent with the schedule
     * @param editing Whether play is paused to edit the schedule
     * @param revealing Whether a new schedule is still being revealed
     * @param locked Whether nothing may change because the app is about to restart into an update
     */
    void refreshGenerate(boolean editing, boolean revealing, boolean locked)
    {
        if(tournament.isActive())
        {
            generateScheduleButton.setText(editing ? "Confirm" : "Modify");
            // A finished tournament, with or without playoffs, can no longer be modified.
            generateScheduleButton.setDisable(tournament.isEntryClosed());
            return;
        }
        generateScheduleButton.setText(tournament.getSchedule().isEmpty() ? "Generate" : "Regenerate");
        boolean disable = locked || revealing || tournament.getPlayers().size() < 2
            || (getGamesEach() == 0 && getPlayoffSpots() == 0);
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

    /** Locks the settings while the tournament's opening ceremony is on its way. */
    public void lockForStart()
    {
        gamesEachSpinner.setDisable(true);
        generateScheduleButton.setDisable(true);
    }

    /** Locks the number of playoff spots once the seeds are decided. */
    public void lockPlayoffSpots() { playersAdvancingSpinner.setDisable(true); }

    public void playGenerated() { ButtonSounds.playScheduleGenerated(generateScheduleButton); }
}
