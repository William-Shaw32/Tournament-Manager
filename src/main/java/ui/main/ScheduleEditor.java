package ui.main;

import java.util.Optional;
import model.Game;
import model.PlayoffLineup;
import model.Schedule;
import model.Tournament;
import ui.dialog.GamesEachDialog;
import ui.schedule.ScheduleSettings;
import ui.sound.ButtonSounds;

/**
 * Generates the schedule during setup, and changes its length and playoffs partway through a tournament.
 * Those later changes are only a draft in the settings until Confirm applies them all together.
 */
final class ScheduleEditor
{
    private final Tournament tournament;
    private final TournamentScreen screen;
    private final TournamentFlow flow;
    /** Whether a new length was chosen in this edit. Choosing the same one again also rebuilds the games. */
    private boolean lengthChosen;

    ScheduleEditor(Tournament tournament, TournamentScreen screen, TournamentFlow flow)
    {
        this.tournament = tournament;
        this.screen = screen;
        this.flow = flow;
    }

    /** Generates a schedule during setup, or starts or confirms an edit during a tournament. */
    void generateOrEdit()
    {
        if(!tournament.isActive()) generate();
        else if(!tournament.isEntryClosed())
        {
            screen.schedule().stopReveal();
            if(screen.isEditing()) confirm();
            else
            {
                screen.beginEditing();
                lengthChosen = false;
                screen.refreshControls();
            }
        }
    }

    /** Follows a setting the user has just changed: a schedule from the old settings no longer applies. */
    void settingChanged()
    {
        if(tournament.isActive())
        {
            PlayoffLineup draft = screen.draftLineup();
            if(draft == null) return;
            draft.setSpots(screen.settings().getPlayoffSpots());
            draft.setThirdPlaceGame(screen.settings().isThirdPlaceGameChosen());
            screen.refreshControls();
            return;
        }
        screen.sweepScheduleAway();
        tournament.clearSchedule();
        screen.refreshSchedule();
    }

    /** Makes a new schedule from the settings and reveals it. */
    private void generate()
    {
        if(screen.schedule().isRevealing()) return;
        screen.schedule().stopReveal();
        ScheduleSettings settings = screen.settings();
        // The settings only offer lengths that suit the roster, so this cannot be reached by stepping.
        if(!tournament.canGenerate(settings.getGamesEach())) return;
        tournament.generateSchedule(settings.getGamesEach(), settings.getPlayoffSpots(), settings.isThirdPlaceGameChosen());
        screen.refreshSchedule();
        screen.schedule().revealAll();
        // An open game log reveals the same round alongside it, under the same sound.
        screen.gameLog().reveal(0, -1, null);
        settings.playGenerated();
    }

    /** Asks for a new length while editing, from those that keep every game already played. */
    void adjustGamesEach()
    {
        if(!tournament.isActive() || !screen.isEditing() || tournament.isEntryClosed()) return;
        if(screen.isBlockedByScore("Cannot adjust games each while there is an active game score")) return;
        int current = screen.settings().getGamesEach();
        Optional<Integer> gamesEach = GamesEachDialog.ask(screen.window(), GamesEachDialog.Purpose.ADJUST_LENGTH,
            tournament.lengthOptions(current), current, tournament.getPlayers().size(), tournament.getSchedule());
        if(gamesEach.isEmpty()) return;
        screen.settings().setGamesEach(gamesEach.get());
        lengthChosen = true;
        screen.refreshControls();
    }

    /** Applies everything that was changed and resumes play. */
    private void confirm()
    {
        boolean rebuilt = lengthChosen;
        PlayoffLineup lineup = screen.draftLineup();
        Schedule current = tournament.getSchedule();
        boolean playoffsChanged = lineup.getSpots() != current.getPlayoffPlayerCount()
            || lineup.hasThirdPlaceGame() != (current.getThirdPlaceGame() != null);
        // A confirmed change is acknowledged with a soft pop before anything else moves.
        ButtonSounds.Cue confirmed = rebuilt || playoffsChanged
            ? ButtonSounds.playChangesApplied(screen.window().getScene()) : null;
        TournamentFlow.Before before = flow.beginChange();
        Schedule edited = rebuilt ? tournament.previewLength(screen.settings().getGamesEach()) : current;
        if(rebuilt || playoffsChanged)
            turnToRoundRobin(edited, rebuilt ? edited.nextUnplayedIndex(0) : tournament.getCurrentGameIndex());
        // A waiting playoff game may be replaced or removed by this edit.
        Game waiting = tournament.getCurrentGame();
        boolean gameReplaced = rebuilt || waiting == null || waiting.isPlayoff();
        tournament.applyEdit(edited, lineup);

        screen.settings().setThirdPlaceGame(lineup.hasThirdPlaceGame());
        screen.endEditing();
        lengthChosen = false;
        if(rebuilt) screen.scoreboard().clear();
        screen.standings().refreshRows();
        screen.refreshSchedule();
        if(gameReplaced)
        {
            if(tournament.getCurrentGame() == null) screen.scoreboard().clear();
            flow.loadCurrentGame();
        }
        screen.refreshControls();
        flow.finishChange(before, 0);
        if(rebuilt)
        {
            // The schedule sound queues behind the pop, and the new games stay hidden until it ends.
            screen.settings().playGenerated();
            screen.revealRebuiltSchedule(confirmed::isFinished);
        }
    }

    /**
     * Leaves the playoff pages before their games or the number of pages change. If a rebuild adds a round
     * to the round robin, loading the next game turns to it afterwards.
     */
    private void turnToRoundRobin(Schedule edited, int upcomingIndex)
    {
        int lastExistingRound = tournament.getSchedule().getRoundRobinRounds().size() - 1;
        Game upcoming = edited.getGame(upcomingIndex);
        int round = upcoming != null && !upcoming.isPlayoff()
            ? edited.getRoundIndex(upcomingIndex) : edited.getRoundRobinRounds().size() - 1;
        if(lastExistingRound >= 0 && round >= 0) screen.schedule().turnTo(Math.min(round, lastExistingRound));
    }
}
