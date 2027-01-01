package ui.main;

import java.util.List;
import java.util.Optional;
import javafx.animation.AnimationTimer;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import model.Game;
import model.Player;
import model.StandingsSnapshot;
import model.Tournament;
import ui.bracket.BracketDiagram;
import ui.cutscene.CutscenePlayer;
import ui.dialog.Alerts;
import ui.motion.ViewerPortal;
import ui.motion.VisibilityFade;
import ui.scoreboard.ScoreboardPanel;
import ui.sound.ButtonSounds;
import ui.standings.StandingsPanel;

/**
 * Moves the tournament from one stage to the next, and times the animations and cutscenes between them: its
 * start, each game, the playoffs, the final, the podium, and its end.
 */
final class TournamentFlow
{
    /**
     * What the screen showed just before a change in the middle of a tournament
     * @param game The game on the scoreboard, or null
     */
    record Before(ScoreboardPanel.Leaving game, List<Player> order, StandingsSnapshot standings) {}

    /** The longest the next step waits for the standings and bracket to settle. */
    private static final long SETTLE_LIMIT_NANOS = 2_000_000_000L;
    /** Stands for the seeds in place of a completed round. */
    private static final int SEEDS = -1;

    private final Tournament tournament;
    private final TournamentScreen screen;
    private final StandingsPanel standings;
    private final ScoreboardPanel scoreboard;
    private final CutscenePlayer cutscenes;
    private final UpdateFlow updates;

    TournamentFlow(Tournament tournament, TournamentScreen screen, UpdateFlow updates)
    {
        this.tournament = tournament;
        this.screen = screen;
        this.updates = updates;
        standings = screen.standings();
        scoreboard = screen.scoreboard();
        cutscenes = screen.cutscenes();
    }

    // ===== Starting and ending =====

    void startOrEnd()
    {
        scoreboard.finishTransition();
        if(screen.isEditing() || cutscenes.isPlaying()) return;
        standings.finishChanges();
        if(tournament.isActive()) end();
        else start();
    }

    /** Starts the tournament and leads into its first game with the ceremonies that suit its format. */
    private void start()
    {
        if(tournament.getSchedule().isEmpty()) return;
        if(tournament.isBracketOnly() && !chooseSeeds()) return;
        screen.schedule().stopReveal();
        tournament.start();
        updates.refresh();
        standings.showActive(true);
        scoreboard.showActive(true);
        // A tick left behind by an option that is no longer offered ends with setup.
        screen.settings().setThirdPlaceGame(tournament.getSchedule().getThirdPlaceGame() != null);
        screen.settings().lockForStart();

        if(!tournament.isBracketOnly()) playOpening(tournament.getOpeningMatchup(), this::startFirstGame);
        else if(tournament.isFinalOnly()) startPlayoffs();
        else
        {
            // The schedule, game log, and bracket show the seeded players first. The ceremony then
            // introduces the first game, and the playoff animation follows it.
            Tournament.Matchup matchup = tournament.getOpeningMatchup();
            cutscenes.lockScreen();
            seedPlayoffs(() -> onceSettled(() -> playOpening(matchup, () -> {
                if(cutscenes.isScreenOpen()) playPlayoffIntro(SEEDS);
                else cutscenes.unlockScreen();
            })));
        }
    }

    /**
     * Offers to shuffle the seeds of a tournament with no round robin to decide them
     * @return False when the start was cancelled
     */
    private boolean chooseSeeds()
    {
        Alert question = Alerts.shuffleSeeds();
        question.initOwner(screen.window());
        ButtonBar.ButtonData answer = ask(question);
        if(answer == ButtonBar.ButtonData.CANCEL_CLOSE) return false;
        if(answer == ButtonBar.ButtonData.YES)
        {
            List<Player> before = standings.getShownOrder();
            tournament.shuffleSeeds();
            standings.showRoster();
            standings.playShuffle(before);
        }
        return true;
    }

    /** Shows a question and gives the answer, counting a closed window as a cancel. */
    private static ButtonBar.ButtonData ask(Alert question)
    {
        Optional<ButtonType> answer = ViewerPortal.showAndWait(question);
        return answer.map(ButtonType::getButtonData).orElse(ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    /** Puts the first game on the scoreboard once the ceremony before it is over. */
    private void startFirstGame()
    {
        cutscenes.unlockScreen();
        if(!cutscenes.isScreenOpen()) return;
        loadCurrentGame();
        animateLoadedGame();
        scoreboard.focusScore();
    }

    /** Ends the tournament after asking, and returns every panel to setup. */
    private void end()
    {
        if(tournament.getSchedule().getNumGamesRemaining() > 0
            && ask(Alerts.endEarly()) == ButtonBar.ButtonData.CANCEL_CLOSE) return;
        ButtonBar.ButtonData clearStatistics = ask(Alerts.clearStats());
        if(clearStatistics == ButtonBar.ButtonData.CANCEL_CLOSE) return;

        // The popup has closed by now, so the pop plays as everything resets.
        ButtonSounds.playChangesApplied(screen.window().getScene());
        // Everything that resets animates out together: the game leaves the scoreboard, its heading fades,
        // eliminated or medalled rows sweep back to their own colour, and the schedule sweeps away.
        standings.finishChanges();
        ScoreboardPanel.Leaving leaving = scoreboard.capture();
        standings.beginRestoring(tournament.getPlayers().stream()
            .filter(player -> player.isEliminated() || player.getPlacement() > 0).toList());
        screen.sweepScheduleAway();
        tournament.end(clearStatistics == ButtonBar.ButtonData.YES);
        updates.refresh();
        standings.showActive(false);
        standings.refreshRows();
        standings.playRestore();
        scoreboard.clear();
        scoreboard.swap(leaving);
        scoreboard.showActive(false);
        screen.settings().resetForSetup();
        screen.refreshSchedule();
    }

    // ===== Playing games =====

    /** Ends the current game, or takes the step that End Game is offering in its place. */
    void endGame()
    {
        scoreboard.finishTransition();
        if(screen.isEditing() || cutscenes.isPlaying()) return;
        if(tournament.isAwaitingVictors()) awardVictors();
        else if(tournament.isAwaitingPlayoffs()) startPlayoffs();
        else if(tournament.isAwaitingFinal()) startFinal();
        // End Game stays disabled until the score can end the game, so this only guards against a stale press.
        else if(tournament.getCurrentGame() != null && scoreboard.isScoreWinning()) finishGame();
    }

    /** Records the score, shows its effect on the standings, and moves on to whatever comes next. */
    private void finishGame()
    {
        screen.schedule().stopReveal();
        standings.finishChanges();
        Game game = tournament.getCurrentGame();
        int completedRound = tournament.getCurrentRoundIndex();
        ScoreboardPanel.Leaving finished = scoreboard.captureResult();
        StandingsSnapshot standingsBefore = new StandingsSnapshot(tournament.getPlayers());
        List<Player> orderBefore = standings.getShownOrder();

        // Only the counts this game changes spin. Setup, resets, and roster changes crossfade instead.
        screen.textMotion().spinGameResult();
        tournament.recordResult(scoreboard.getFirstScore(), scoreboard.getSecondScore());
        scoreboard.showGamesRemaining(tournament.getSchedule().getNumGamesRemaining());
        double reorderEnds = 0;
        if(game.isPlayoff()) standings.refreshRows();
        else
        {
            standings.showRoster();
            Player loser = game.getWinner() == game.getPlayerA() ? game.getPlayerB() : game.getPlayerA();
            // Moves begin as the scoreboard unloads, after the winner's flare.
            reorderEnds = standings.playResult(orderBefore, loser, game.getWinner(), ScoreboardPanel.FLARE_MILLIS);
        }
        scoreboard.playGameEnded();
        // The frozen playoff table is not in finishing order, so those changes happen together.
        standings.holdChanges(standingsBefore, !game.isPlayoff());
        screen.schedule().refreshRows();
        screen.orderUpcomingPlayoffRound();
        tournament.advance();

        if(tournament.getCurrentGame() == null) finishLastGame(finished, reorderEnds);
        else if(game.isPlayoff() && tournament.getCurrentRoundIndex() != completedRound)
        {
            double opensAt = standings.revealBeforeCutscene(ScoreboardPanel.FLARE_MILLIS);
            scoreboard.unloadBefore(finished, () -> {
                standings.finishChanges();
                onceSettled(() -> playPlayoffIntro(completedRound));
            }, opensAt);
        }
        else
        {
            // Games waiting on a Start action leave the scoreboard empty, so nothing loads yet.
            loadCurrentGame();
            scoreboard.swap(finished);
            standings.revealChanges(ScoreboardPanel.FLARE_MILLIS);
        }
    }

    /**
     * Leads to the podium after the last game, or waits when only the round robin is over
     * @param reorderEnds When the standings finish moving, in milliseconds from now
     */
    private void finishLastGame(ScoreboardPanel.Leaving finished, double reorderEnds)
    {
        scoreboard.clear();
        screen.refreshControls();
        if(tournament.isAwaitingVictors())
        {
            // The round robin is complete, but the tournament waits for Award Victors in case playoffs
            // or more games are wanted. The game leaves the scoreboard and the standings settle.
            scoreboard.swap(finished);
            standings.revealChanges(ScoreboardPanel.FLARE_MILLIS);
            return;
        }
        // The final order settles first, then the standings climb from the bottom of the table.
        double awardsEnd = standings.revealBeforeCutscene(Math.max(ScoreboardPanel.FLARE_MILLIS, reorderEnds));
        scoreboard.unloadBefore(finished, this::playPodium,
            Math.max(awardsEnd, StandingsPanel.afterReorder(reorderEnds)));
    }

    /** Prepares the next game, keeping the scoreboard clear while a start action is pending. */
    void loadCurrentGame()
    {
        Game game = tournament.getCurrentGame();
        if(game == null || cutscenes.isHoldingNextGame()) return;
        if(tournament.isAwaitingPlayoffs())
        {
            scoreboard.clear();
            screen.schedule().showRound();
            screen.refreshControls();
            return;
        }
        if(!game.isReady()) return;
        CutscenePlayer.preloadPodium();
        if(tournament.isAwaitingFinal()) scoreboard.clear();
        else scoreboard.showCurrentGame();
        screen.schedule().turnTo(tournament.getCurrentRoundIndex());
        screen.schedule().showRound();
        screen.refreshControls();
    }

    /** Animates in a game that was put on the scoreboard behind a cutscene. */
    private void animateLoadedGame()
    {
        if(!cutscenes.isPlaying()) scoreboard.loadIn();
    }

    /** Moves a game that was dragged to a new place in the schedule, which can change the game being played. */
    void moveGame(int oldIndex, int newIndex)
    {
        if(tournament.getSchedule().isEmpty() || screen.isEditing() || cutscenes.isHoldingNextGame()) return;
        boolean currentGameChanged = tournament.moveGame(oldIndex, newIndex);
        // A dropped row is already in place, so redrawing would only disturb its settle.
        screen.schedule().showRoundIfReordered();
        screen.gameLog().refresh();
        if(!currentGameChanged) return;
        scoreboard.finishTransition();
        ScoreboardPanel.Leaving replaced = scoreboard.capture();
        loadCurrentGame();
        if(replaced == null) animateLoadedGame();
        else scoreboard.swap(replaced);
    }

    // ===== Playoffs, final and podium =====

    private void startPlayoffs() { seedPlayoffs(() -> onceSettled(() -> playPlayoffIntro(SEEDS))); }

    /**
     * Seeds the playoffs and shows them everywhere at once: the schedule, the game log, and an open
     * bracket. Anyone who did not qualify drains from the table, and then the next step runs.
     */
    private void seedPlayoffs(Runnable next)
    {
        CutscenePlayer.preloadFinal();
        standings.finishChanges();
        StandingsSnapshot before = new StandingsSnapshot(tournament.getPlayers());
        // Any tags for opting in and out are gone before the first player goes grey.
        double tagsGone = standings.tagsShowingProperty().get() ? VisibilityFade.FADE_MILLIS : 0;
        tournament.startPlayoffs();
        screen.refreshLineup();
        // The first round is ordered here, while the schedule still shows the round robin.
        screen.orderUpcomingPlayoffRound();
        // A seed shuffle may still be settling, which redrawing the same order would cut short.
        standings.showRosterIfReordered();
        screen.settings().lockPlayoffSpots();
        screen.schedule().showRound();
        screen.refreshViewers();
        if(!standings.holdChanges(before, true))
        {
            next.run();
            return;
        }
        // Players with no games left drain, or take third, from the bottom of the table before the playoffs open.
        scoreboard.waitBefore(() -> {
            standings.finishChanges();
            next.run();
        }, standings.revealBeforeCutscene(tagsGone));
    }

    /**
     * Runs the next step once the standings have settled into a new order, such as after a shuffle, and an
     * open bracket has finished loading the players who have just advanced
     */
    private void onceSettled(Runnable next)
    {
        screen.refreshViewers();
        if(!isSettling())
        {
            next.run();
            return;
        }
        long giveUpAt = System.nanoTime() + SETTLE_LIMIT_NANOS;
        new AnimationTimer()
        {
            @Override public void handle(long now)
            {
                if(isSettling() && now < giveUpAt) return;
                stop();
                next.run();
            }
        }.start();
    }

    private boolean isSettling() { return standings.isReordering() || screen.bracket().isAdvancing(); }

    private void playOpening(Tournament.Matchup matchup, Runnable onFinished)
    {
        cutscenes.playOpening(matchup, () -> {
            scoreboard.clear();
            screen.refreshControls();
        }, onFinished);
    }

    /**
     * Shows a completed round, or the seeds when no round has been played, and then loads the next game
     * @param completedRound The round, or {@link #SEEDS}
     */
    private void playPlayoffIntro(int completedRound)
    {
        // A bracket too large to show has no round animation; the next game simply loads in.
        if(!BracketDiagram.isShowable(tournament.getSchedule()))
        {
            scoreboard.clear();
            startPlayoffGame();
            return;
        }
        cutscenes.playPlayoffs(tournament.getSchedule(), completedRound, () -> {
            scoreboard.clear();
            screen.schedule().turnTo(completedRound == SEEDS ? tournament.getCurrentRoundIndex() : completedRound);
            screen.schedule().showRound();
            screen.refreshControls();
        }, this::startPlayoffGame);
    }

    private void startPlayoffGame()
    {
        loadCurrentGame();
        cutscenes.unlockScreen();
        if(!cutscenes.isScreenOpen()) return;
        animateLoadedGame();
        scoreboard.focusNextStep();
    }

    private void startFinal()
    {
        tournament.startFinal();
        Game championship = tournament.getCurrentGame();
        cutscenes.playFinal(championship.getPlayerA(), championship.getPlayerB(), screen::refreshControls,
            this::startFirstGame);
    }

    /**
     * Ends a tournament with no playoffs: the top three take their places with the usual climbing award,
     * then the podium opens. Nothing can be changed afterwards.
     */
    private void awardVictors()
    {
        standings.finishReorder();
        standings.finishChanges();
        StandingsSnapshot before = new StandingsSnapshot(tournament.getPlayers());
        tournament.awardVictors();
        standings.refreshRows();
        standings.holdChanges(before, true);
        screen.refreshControls();
        ButtonSounds.playChangesApplied(screen.window().getScene());
        scoreboard.waitBefore(this::playPodium, standings.revealBeforeCutscene(0));
    }

    /** Settles the standings and reveals the podium, once every place on it has been decided. */
    private void playPodium()
    {
        standings.finishReorder();
        standings.finishChanges();
        List<Player> podium = tournament.getPodium();
        if(podium.isEmpty()) return;
        cutscenes.playPodium(podium, () -> {
            cutscenes.unlockScreen();
            if(cutscenes.isScreenOpen()) scoreboard.focusStartOrEnd();
        });
    }

    // ===== Changes during play =====

    /**
     * Notes how the scoreboard and standings look just before a player is added or removed mid-tournament,
     * or an edit is confirmed, so the change can animate the same way the end of a game does
     */
    Before beginChange()
    {
        scoreboard.finishTransition();
        standings.finishReorder();
        standings.finishChanges();
        return new Before(scoreboard.capture(), standings.getShownOrder(),
            new StandingsSnapshot(tournament.getPlayers()));
    }

    /**
     * Plays everything the change altered: the standings glide to their new order, the scoreboard unloads
     * the old game and loads the new one, and any medals or eliminations animate. When the change has
     * finished the tournament, the podium follows, just as it does after the last game.
     * @param standingsDelay How long the standings wait before moving, such as for a departing row
     */
    void finishChange(Before before, double standingsDelay)
    {
        standings.playChange(before.order(), standingsDelay);
        standings.holdChanges(before.standings(), true);
        if(tournament.isDecided())
        {
            scoreboard.unloadBefore(before.game(), this::playPodium, standings.revealBeforeCutscene(0));
            return;
        }
        standings.revealChanges(0);
        if(scoreboard.isStillShowing(before.game())) return;
        if(before.game() == null) animateLoadedGame();
        else scoreboard.swap(before.game());
    }
}
