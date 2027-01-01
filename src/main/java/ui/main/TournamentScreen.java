package ui.main;

import java.util.function.BooleanSupplier;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.stage.Window;
import model.Game;
import model.PlayoffLineup;
import model.Schedule;
import model.Tournament;
import ui.bracket.BracketWindow;
import ui.cutscene.CutscenePlayer;
import ui.dialog.Alerts;
import ui.gamelog.GameLogWindow;
import ui.motion.TextMotion;
import ui.motion.ViewerPortal;
import ui.schedule.SchedulePanel;
import ui.schedule.ScheduleSettings;
import ui.scoreboard.ScoreboardPanel;
import ui.standings.StandingsPanel;

/**
 * Everything on screen for one tournament: the three panels, the two viewer windows, and the cutscenes. It
 * holds the updates that involve several of them at once, so they always agree with the tournament.
 */
final class TournamentScreen
{
    private final Tournament tournament;
    private final Parent root;
    private final StandingsPanel standings;
    private final ScoreboardPanel scoreboard;
    private final SchedulePanel schedule;
    private final CutscenePlayer cutscenes;
    private final BracketWindow bracket;
    private final GameLogWindow gameLog;
    private final TextMotion textMotion;
    /** The playoffs as they are being edited, or null unless play is paused to edit the schedule. */
    private PlayoffLineup draft;
    /** Whether nothing may change because the app is about to restart into an update. */
    private boolean locked;

    TournamentScreen(Tournament tournament, Parent root, StandingsPanel standings, ScoreboardPanel scoreboard,
        SchedulePanel schedule, CutscenePlayer cutscenes, TextMotion textMotion)
    {
        this.tournament = tournament;
        this.root = root;
        this.standings = standings;
        this.scoreboard = scoreboard;
        this.schedule = schedule;
        this.cutscenes = cutscenes;
        this.textMotion = textMotion;
        bracket = new BracketWindow(tournament::getSchedule);
        gameLog = new GameLogWindow(tournament::getSchedule);
    }

    StandingsPanel standings() { return standings; }
    ScoreboardPanel scoreboard() { return scoreboard; }
    SchedulePanel schedule() { return schedule; }
    ScheduleSettings settings() { return schedule.getSettings(); }
    CutscenePlayer cutscenes() { return cutscenes; }
    BracketWindow bracket() { return bracket; }
    GameLogWindow gameLog() { return gameLog; }
    TextMotion textMotion() { return textMotion; }

    Window window() { return root.getScene().getWindow(); }

    /** Whether play is paused while the schedule is being edited. */
    boolean isEditing() { return draft != null; }

    /** Pauses play to edit the schedule, starting from the playoffs as they are. */
    void beginEditing() { draft = tournament.previewLineup(); }

    void endEditing() { draft = null; }

    /** The playoffs as they will be once the edit is confirmed, or null when nothing is being edited. */
    PlayoffLineup draftLineup() { return draft; }

    /** Locks everything that changes the tournament, or gives it back. */
    void setLocked(boolean locked)
    {
        this.locked = locked;
        refreshControls();
    }

    /** Keeps every control consistent with the stage of the tournament, without touching the game or its score. */
    void refreshControls()
    {
        boolean introducing = cutscenes.isIntroducing();
        boolean editing = isEditing();
        standings.refresh(editing, introducing, locked);
        refreshLineup();
        scoreboard.refresh(editing, introducing, locked);
        schedule.refresh(editing, locked);
        refreshViewers();
        refreshRevealControls();
    }

    /** Shows who is in the playoffs while that can be chosen, following the settings during an edit. */
    void refreshLineup()
    {
        PlayoffLineup lineup = !tournament.canChooseLineup() ? null
            : isEditing() ? draft : tournament.previewLineup();
        standings.showLineup(lineup, isEditing() || locked || cutscenes.isIntroducing());
    }

    /** Keeps the controls that wait for the schedule's reveal consistent with it. */
    void refreshRevealControls() { schedule.refreshRevealControls(isEditing(), locked); }

    /** Updates the game log and bracket, if they have been opened. */
    void refreshViewers()
    {
        gameLog.refresh();
        bracket.refresh();
    }

    /** Shows the tournament's schedule after it has been replaced or changed. */
    void refreshSchedule()
    {
        schedule.fitPages();
        scoreboard.showGamesRemaining(tournament.getSchedule().getNumGamesRemaining());
        refreshControls();
        schedule.showGames();
    }

    /**
     * Sweeps the schedule away, along with an open game log. Call this just before the schedule is
     * discarded, and {@link #refreshSchedule} just after.
     */
    void sweepScheduleAway()
    {
        schedule.sweepAway();
        if(!tournament.getSchedule().isEmpty()) gameLog.clear();
    }

    /**
     * Brings a rebuilt schedule back to the current round and reveals its unfinished games
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    void revealRebuiltSchedule(BooleanSupplier ready)
    {
        Schedule rebuilt = tournament.getSchedule();
        Game current = tournament.getCurrentGame();
        if(current == null || current.isPlayoff() || rebuilt.playoffsStarted()) return;
        int round = tournament.getCurrentRoundIndex();
        int firstPending = tournament.getCurrentGameIndex() - rebuilt.getRoundStartIndex(round);
        gameLog.reveal(round, firstPending, ready);
        schedule.revealRemaining(round, firstPending, ready);
    }

    /**
     * Orders the next playoff round by rest as soon as its players are known, before the schedule turns to it.
     * If that round is already on screen, the schedule and game log first go back to the round that has just
     * finished, so its games are never seen changing places.
     */
    void orderUpcomingPlayoffRound()
    {
        int upcoming = tournament.getPlayoffRoundToOrder();
        if(upcoming < 0) return;
        schedule.leaveRound(upcoming);
        gameLog.leaveRound(upcoming);
        tournament.orderPlayoffRound(upcoming);
    }

    /**
     * Explains that something cannot be done while the current game has a score
     * @return Whether there is a score in the way
     */
    boolean isBlockedByScore(String reason)
    {
        if(!tournament.isActive() || !scoreboard.hasScore()) return false;
        Alert warning = Alerts.blocked(reason);
        warning.initOwner(window());
        ViewerPortal.showAndWait(warning);
        return true;
    }
}
