package ui.main;

import model.Player;
import model.PlayoffLineup;
import model.Tournament;

/**
 * Opts players in and out of the playoffs once the round robin is over. Each choice applies at once, and the
 * playoff spots follow it. Nobody is eliminated until the playoffs start.
 */
final class LineupEditor
{
    private static final String NEEDS_FOUR = "A 3rd Place Game needs at least 4 players";
    private static final String NEEDS_TWO = "Playoffs need at least 2 players";

    private final Tournament tournament;
    private final TournamentScreen screen;

    LineupEditor(Tournament tournament, TournamentScreen screen)
    {
        this.tournament = tournament;
        this.screen = screen;
    }

    /** Opts a player out if they are in, or in if they are out, explaining when there are too few to opt out. */
    void toggle(Player player)
    {
        if(screen.isEditing() || !tournament.canChooseLineup()) return;
        PlayoffLineup lineup = tournament.previewLineup();
        if(lineup.canOptIn(player)) lineup.optIn(player);
        else if(lineup.canOptOut(player)) lineup.optOut(player);
        else
        {
            screen.standings().explainOptOut(player, lineup.hasThirdPlaceGame() ? NEEDS_FOUR : NEEDS_TWO);
            return;
        }
        tournament.applyEdit(tournament.getSchedule(), lineup);
        screen.settings().showPlayed(screen.settings().getGamesEach());
        screen.refreshSchedule();
    }
}
