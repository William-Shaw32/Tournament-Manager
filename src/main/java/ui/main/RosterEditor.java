package ui.main;

import java.util.List;
import java.util.Optional;
import javafx.scene.paint.Color;
import model.Player;
import model.RosterChange;
import model.Tournament;
import ui.dialog.GamesEachDialog;
import ui.standings.StandingsPanel;
import ui.style.PlayerColours;

/**
 * Adds, removes and renames players. During setup a change happens at once and clears the schedule. During
 * a tournament it needs a new length to be confirmed first, and cancelling leaves everything as it was.
 */
final class RosterEditor
{
    private final Tournament tournament;
    private final TournamentScreen screen;
    private final TournamentFlow flow;
    private double firstPlayerHue;

    RosterEditor(Tournament tournament, TournamentScreen screen, TournamentFlow flow)
    {
        this.tournament = tournament;
        this.screen = screen;
        this.flow = flow;
    }

    /** Adds a player. During a tournament this first shows what the change would do, and waits to be confirmed. */
    void add()
    {
        if(tournament.isActive())
        {
            if(isLocked()) return;
            change(tournament.previewAddition(createPlayer()));
            return;
        }
        int previousPlayers = tournament.getPlayers().size();
        // Each new roster starts from a random hue, and every colour after it fills the biggest gap left.
        if(previousPlayers == 0) firstPlayerHue = Math.random() * 360;
        Player newcomer = createPlayer();
        screen.sweepScheduleAway();
        tournament.addPlayer(newcomer);
        screen.settings().followRoster(previousPlayers);
        screen.standings().addRow(newcomer);
        screen.refreshSchedule();
    }

    /** Removes a player. During a tournament this first shows what the change would do, and waits to be confirmed. */
    void remove(Player departing)
    {
        if(tournament.isActive())
        {
            if(tournament.getPlayers().size() <= 2 || isLocked()) return;
            change(tournament.previewRemoval(departing));
            return;
        }
        int previousPlayers = tournament.getPlayers().size();
        screen.standings().beginRemoving(departing);
        screen.sweepScheduleAway();
        tournament.removePlayer(departing);
        screen.settings().followRoster(previousPlayers);
        screen.standings().showRoster();
        screen.refreshSchedule();
    }

    /** Changes a player's name everywhere it is shown. */
    void rename(Player player, String name)
    {
        String before = player.getName();
        player.setName(name);
        screen.standings().refreshRows();
        screen.refreshViewers();
        screen.bracket().renamed(before, name);
        if(tournament.getSchedule().isEmpty()) return;
        // The table keeps its own editing look, while the schedule and scoreboard crossfade to the new name.
        screen.schedule().showRound();
        screen.schedule().renamed(before, name);
        screen.scoreboard().renamed(player, before);
    }

    /** Temporary names reflect the new roster size and may be duplicated. */
    private Player createPlayer()
    {
        List<Player> players = tournament.getPlayers();
        // The colour that stands apart most from everyone else, which a removed player's gap can supply.
        Color colour = PlayerColours.next(players.stream().map(Player::getColour).toList(), firstPlayerHue);
        return new Player("Player " + (players.size() + 1), colour);
    }

    /** Whether the roster cannot change right now, explaining why when it is only because of a score. */
    private boolean isLocked()
    {
        return screen.isEditing() || tournament.isEntryClosed()
            || screen.isBlockedByScore("Cannot add or remove player while there is an active game score");
    }

    /** Changes the roster during a tournament, once a length that suits it has been confirmed. */
    private void change(RosterChange change)
    {
        boolean joining = change.kind() == RosterChange.Kind.ADDITION;
        int currentGamesEach = screen.settings().getGamesEach();
        Optional<Integer> gamesEach = GamesEachDialog.ask(screen.window(),
            joining ? GamesEachDialog.Purpose.ADD_PLAYER : GamesEachDialog.Purpose.REMOVE_PLAYER,
            change.lengthOptions(currentGamesEach), currentGamesEach, change.roster().size(), change.schedule());
        if(gamesEach.isEmpty()) return;

        StandingsPanel standings = screen.standings();
        TournamentFlow.Before before = flow.beginChange();
        if(!joining)
        {
            standings.beginRemoving(change.player());
            standings.clearSelection();
        }
        tournament.apply(change, gamesEach.get());
        screen.settings().showPlayed(gamesEach.get());
        if(joining) standings.showGrownRoster();
        else standings.showRoster();
        screen.scoreboard().clear();
        screen.refreshSchedule();
        flow.loadCurrentGame();
        if(joining)
        {
            standings.highlightNewcomer(change.player());
            flow.finishChange(before, 0);
        }
        else
        {
            standings.playRemoved();
            // The rest of the table waits for the departing row to go out before closing ranks.
            flow.finishChange(before, StandingsPanel.DEPARTURE_MILLIS);
            screen.schedule().strikeOut(tournament.getDiscountedInCurrentRound(change.player()));
        }
        screen.revealRebuiltSchedule(null);
    }
}
