package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * One tournament from setup to podium: its roster, its schedule, the game being played, and the stage it
 * has reached. It holds every rule about what may happen next and knows nothing about the screen.
 *
 * <p>The stages are setup, the round robin, a pause before the playoffs or before the victors of a round
 * robin are awarded, the playoffs, and finally a finished tournament waiting to be ended.
 */
public final class Tournament
{
    /** The two players introduced before the first game. */
    public record Matchup(Player first, Player second) {}

    /** The roster in standings order, which is also the seed order unless players opted in or out. */
    private final List<Player> players = new ArrayList<>();
    private final Map<Player, Player.Statistics> standingsBaseline = new IdentityHashMap<>();
    private Schedule schedule = new Schedule();
    private Game currentGame;
    private int currentGameIndex;
    private boolean active;
    /**
     * A round robin with no playoffs waits after its last game until the victors are awarded, so playoffs
     * or more games can still be added.
     */
    private boolean victorsAwarded;
    private boolean finalStarted;
    /** Who plays in the playoffs, or null while that is still simply the top of the standings. */
    private PlayoffLineup lineup;

    /** The roster in standings order. It cannot be changed directly. */
    public List<Player> getPlayers() { return Collections.unmodifiableList(players); }

    public Schedule getSchedule() { return schedule; }

    /** The game being played or waiting to start, or null when there is none. */
    public Game getCurrentGame() { return currentGame; }

    /** Where the current game sits in the whole schedule. */
    public int getCurrentGameIndex() { return currentGameIndex; }

    /** The round holding the current game. Only meaningful while there is one. */
    public int getCurrentRoundIndex() { return schedule.getRoundIndex(currentGameIndex); }

    // ===== Stages =====

    /** Whether the tournament has been started and not yet ended. */
    public boolean isActive() { return active; }

    /** Whether the schedule is a playoff bracket with no round robin before it. */
    public boolean isBracketOnly() { return schedule.hasPlayoffs() && schedule.getRoundRobinRounds().isEmpty(); }

    /** Whether the championship is the only game in the whole tournament. */
    public boolean isFinalOnly() { return isBracketOnly() && schedule.getNumGamesRemaining() == 1; }

    /** Whether the round robin is over and the playoffs are waiting to be started. */
    public boolean isAwaitingPlayoffs()
    {
        return active && !schedule.playoffsStarted() && currentGame != null && currentGame.isPlayoff();
    }

    /** Whether a round robin with no playoffs has played every game and is waiting for its victors. */
    public boolean isAwaitingVictors()
    {
        return active && !victorsAwarded && !schedule.isEmpty() && !schedule.hasPlayoffs()
            && schedule.getNumGamesRemaining() == 0;
    }

    /** Whether the championship game is next and has not been introduced yet. */
    public boolean isAwaitingFinal()
    {
        return active && !finalStarted && schedule.playoffsStarted() && currentGame != null
            && currentGame.isReady() && currentGame == schedule.getChampionshipGame();
    }

    /** Whether every result is in and the podium is decided. */
    public boolean isDecided()
    {
        return active && currentGame == null && !schedule.isEmpty() && schedule.getNumGamesRemaining() == 0
            && !isAwaitingVictors();
    }

    /**
     * Whether the roster and schedule can no longer change, because the playoffs have started or the victors
     * of a tournament with no playoffs have been awarded.
     */
    public boolean isEntryClosed()
    {
        return schedule.playoffsStarted() || (!schedule.isEmpty() && !schedule.hasPlayoffs()
            && schedule.getNumGamesRemaining() == 0 && victorsAwarded);
    }

    /** Whether a number of playoff spots can include a third place game with this roster. */
    public boolean offersThirdPlaceGame(int playoffSpots)
    {
        return Schedule.offersThirdPlaceGame(playoffSpots, players.size());
    }

    /** Whether a score ends a game: it is not tied, and someone has reached the score to win. */
    public static boolean isWinningScore(int first, int second, int scoreToWin)
    {
        return first != second && (first >= scoreToWin || second >= scoreToWin);
    }

    /** Players who earned a place, best first. Empty until first and second are both decided. */
    public List<Player> getPodium()
    {
        if(schedule.getNumGamesRemaining() != 0) return List.of();
        List<Player> podium = players.stream()
            .filter(player -> player.getPlacement() >= 1 && player.getPlacement() <= 3)
            .sorted(Comparator.comparingInt(Player::getPlacement))
            .toList();
        boolean decided = podium.size() >= 2 && podium.get(0).getPlacement() == 1 && podium.get(1).getPlacement() == 2;
        return decided ? podium : List.of();
    }

    // ===== Setup =====

    /** Adds a player during setup, which clears any schedule. */
    public void addPlayer(Player player)
    {
        requireSetup();
        players.add(player);
        clearSchedule();
    }

    /** Removes a player during setup, which clears any schedule. */
    public void removePlayer(Player player)
    {
        requireSetup();
        players.remove(player);
        clearSchedule();
    }

    /** Whether a round robin of this length can be made for the roster. An odd roster needs an even length. */
    public boolean canGenerate(int gamesEach)
    {
        return players.size() >= 2 && (gamesEach % 2 == 0 || players.size() % 2 == 0);
    }

    /**
     * Makes a new schedule during setup
     * @param gamesEach Round robin games for each player, or 0 to play only a bracket
     * @param playoffSpots How many players advance, or 0 for no playoffs
     * @param thirdPlaceGame Whether to include a third place game
     */
    public void generateSchedule(int gamesEach, int playoffSpots, boolean thirdPlaceGame)
    {
        requireSetup();
        Schedule generated = gamesEach == 0 ? new Schedule()
            : new ScheduleBuilder(new ArrayList<>(players), gamesEach).build();
        generated.setPlayoffs(playoffSpots, thirdPlaceGame);
        schedule = generated;
        currentGameIndex = 0;
    }

    /** Discards the schedule during setup, after the roster or a setting changes. */
    public void clearSchedule()
    {
        requireSetup();
        schedule = new Schedule();
        currentGame = null;
        currentGameIndex = 0;
    }

    /** Seeds a bracket-only tournament at random instead of by the standings. */
    public void shuffleSeeds()
    {
        requireSetup();
        Collections.shuffle(players);
    }

    private void requireSetup()
    {
        if(active) throw new IllegalStateException("The tournament has already started");
    }

    // ===== Play =====

    /** Starts the tournament at its first game, keeping any statistics from earlier tournaments. */
    public void start()
    {
        requireSetup();
        active = true;
        victorsAwarded = false;
        finalStarted = false;
        lineup = null;
        standingsBaseline.clear();
        for(Player player : players) standingsBaseline.put(player, player.statistics());
        clearResults();
        currentGameIndex = 0;
        currentGame = schedule.getGame(0);
    }

    /**
     * The players of the first game. The first playoff game uses seeded slots, including when other players
     * received byes, so a bracket-only tournament resolves just this matchup before the playoffs start.
     */
    public Matchup getOpeningMatchup()
    {
        if(!isBracketOnly()) return new Matchup(currentGame.getPlayerA(), currentGame.getPlayerB());
        return new Matchup(players.get(currentGame.getSlotA().getSeed() - 1),
            players.get(currentGame.getSlotB().getSeed() - 1));
    }

    /**
     * Records the current game's result. The round robin moves the standings, while the playoffs leave the
     * qualifying order and statistics frozen and eliminate anyone with no games left. Call {@link #advance}
     * to move on to the next game.
     */
    public void recordResult(int firstScore, int secondScore)
    {
        Player first = currentGame.getPlayerA();
        Player second = currentGame.getPlayerB();
        if(!currentGame.isPlayoff())
        {
            first.updateStats(firstScore, secondScore);
            second.updateStats(secondScore, firstScore);
            players.sort(null);
        }
        currentGame.finish(firstScore, secondScore);
        if(currentGame.isPlayoff())
        {
            // A semifinal loser may still have a third place game to play.
            first.setEliminated(!schedule.hasRemainingPlayoffGame(first));
            second.setEliminated(!schedule.hasRemainingPlayoffGame(second));
        }
        updatePlacements();
    }

    /** Moves to the next unplayed game, or to none when every game has been played. */
    public void advance()
    {
        selectNextUnplayed(currentGameIndex + 1);
    }

    /** Whether the round robin is over and the playoffs have not started, so players can opt in or out. */
    public boolean canChooseLineup()
    {
        return isAwaitingVictors() || (isAwaitingPlayoffs() && !isBracketOnly());
    }

    /** A copy of who is in the playoffs, to change and then apply with {@link #applyEdit}. */
    public PlayoffLineup previewLineup()
    {
        return lineup != null ? lineup.copy()
            : new PlayoffLineup(players, schedule.getPlayoffPlayerCount(), schedule.getThirdPlaceGame() != null);
    }

    /** Seeds the bracket with everyone who is in, by the standings, and eliminates anyone who is not. */
    public void startPlayoffs()
    {
        schedule.startPlayoffs(previewLineup().getSeeds());
        currentGame = schedule.getGame(currentGameIndex);
        // Anyone playing for third place still has a game, even without a playoff spot.
        for(Player player : players) player.setEliminated(!schedule.hasRemainingPlayoffGame(player));
        // With 2 playoff spots and no third place game, the standings have already decided third.
        updatePlacements();
    }

    /** The next playoff round, once its players are known and it still has to be ordered by rest, or -1. */
    public int getPlayoffRoundToOrder() { return schedule.getPlayoffRoundToOrder(); }

    /** Orders a playoff round by rest, which can change which of its games comes first. */
    public void orderPlayoffRound(int round)
    {
        schedule.orderPlayoffRound(round);
        currentGame = schedule.getGame(currentGameIndex);
    }

    /** Lets the championship game begin after its introduction. */
    public void startFinal() { finalStarted = true; }

    /** Ends the wait after a round robin with no playoffs, placing its top three. */
    public void awardVictors()
    {
        victorsAwarded = true;
        updatePlacements();
    }

    /**
     * Returns to setup with the same roster
     * @param clearStatistics Whether everyone starts the next tournament from zero
     */
    public void end(boolean clearStatistics)
    {
        if(clearStatistics) for(Player player : players) player.clearStats();
        active = false;
        victorsAwarded = false;
        lineup = null;
        clearResults();
        clearSchedule();
    }

    /**
     * Moves a game within its round
     * @return Whether a different game is now the current one
     */
    public boolean moveGame(int oldIndex, int newIndex)
    {
        schedule.changeGameIndex(oldIndex, newIndex);
        if(!active || currentGame == null) return false;
        Game next = schedule.getGame(currentGameIndex);
        if(next == currentGame) return false;
        currentGame = next;
        return true;
    }

    // ===== Changes during play =====

    /** Previews adding a player. Nothing changes until the preview is applied. */
    public RosterChange previewAddition(Player newcomer)
    {
        List<Player> roster = new ArrayList<>(players);
        roster.add(newcomer);
        return new RosterChange(RosterChange.Kind.ADDITION, newcomer, roster, schedule);
    }

    /** Previews removing a player, whose played games stop counting. Nothing changes until it is applied. */
    public RosterChange previewRemoval(Player departing)
    {
        List<Player> roster = new ArrayList<>(players);
        roster.remove(departing);
        Schedule remaining = schedule.withoutPlayer(departing);
        // More players may have been configured to advance, or play for third, than now remain.
        remaining.fitPlayoffsTo(roster.size());
        return new RosterChange(RosterChange.Kind.REMOVAL, departing, roster, remaining);
    }

    /**
     * Applies a previewed roster change, rebuilding the unplayed games for the chosen length. The schedule
     * and standings are both calculated first, so a failure leaves the tournament unchanged.
     */
    public void apply(RosterChange change, int gamesEach)
    {
        Schedule rebuilt = ScheduleRebuilder.rebuild(change.roster(), change.schedule(), gamesEach);
        if(change.kind() == RosterChange.Kind.REMOVAL)
        {
            Map<Player, Player.Statistics> standings =
                TournamentStandings.calculate(change.roster(), rebuilt, standingsBaseline);
            players.remove(change.player());
            for(Player player : players) player.restoreStatistics(standings.get(player));
        }
        else
        {
            players.add(change.player());
            standingsBaseline.put(change.player(), change.player().statistics());
        }
        players.sort(null);
        schedule = rebuilt;
        // The standings have moved, so the spots are filled from the top of them again.
        lineup = null;
        clearResults();
        selectNextUnplayed(0);
        updatePlacements();
    }

    /** The lengths the round robin could change to while keeping every game already played. */
    public ScheduleFeasibility.Options lengthOptions(int gamesEach)
    {
        return new ScheduleFeasibility(players, schedule).nearestOptions(gamesEach);
    }

    /** The schedule with its unplayed games rebuilt for a new length, for {@link #applyEdit}. */
    public Schedule previewLength(int gamesEach)
    {
        return ScheduleRebuilder.rebuild(players, schedule, gamesEach);
    }

    /**
     * Applies a confirmed schedule edit. Who opted in or out is only kept while the round robin stays over,
     * since more games can change the standings.
     * @param edited A schedule from {@link #previewLength}, or the current one when the length is unchanged
     * @param playoffs Who plays in the playoffs, from {@link #previewLineup}
     */
    public void applyEdit(Schedule edited, PlayoffLineup playoffs)
    {
        boolean rebuilt = edited != schedule;
        edited.setPlayoffs(playoffs.getSpots(), playoffs.hasThirdPlaceGame());
        schedule = edited;
        // A waiting playoff game may have been replaced or removed by this edit.
        if(rebuilt || currentGame == null || (!schedule.playoffsStarted() && currentGame.isPlayoff()))
            selectNextUnplayed(0);
        lineup = canChooseLineup() ? playoffs.copy() : null;
        updatePlacements();
    }

    /** The current round's games that were just discounted because this player left. */
    public List<Game> getDiscountedInCurrentRound(Player departed)
    {
        if(currentGame == null || currentGame.isPlayoff() || schedule.playoffsStarted()) return List.of();
        return schedule.getGamesInRound(getCurrentRoundIndex()).stream()
            .filter(game -> game.isDiscounted() && (game.getPlayerA() == departed || game.getPlayerB() == departed))
            .toList();
    }

    private void selectNextUnplayed(int from)
    {
        currentGameIndex = schedule.nextUnplayedIndex(from);
        currentGame = schedule.getGame(currentGameIndex);
    }

    private void clearResults()
    {
        for(Player player : players)
        {
            player.setEliminated(false);
            player.setPlacement(0);
        }
    }

    /** Awards podium places only once their deciding results are known. */
    private void updatePlacements()
    {
        for(Player player : players) player.setPlacement(0);
        if(schedule.hasPlayoffs()) placePlayoffFinishers();
        else if(!schedule.isEmpty() && schedule.getNumGamesRemaining() == 0 && victorsAwarded)
        {
            // Uses the round robin standings as shown, so exact ties keep their displayed order.
            for(Player player : players) player.setEliminated(true);
            for(int place = 1; place <= Math.min(3, players.size()); place++)
                players.get(place - 1).setPlacement(place);
        }
    }

    /** Records first, second, and third place as far as the playoffs have decided them. */
    private void placePlayoffFinishers()
    {
        Game championship = schedule.getChampionshipGame();
        if(championship.getWinner() != null)
        {
            championship.getWinner().setPlacement(1);
            loserOf(championship).setPlacement(2);
        }
        Game thirdPlaceGame = schedule.getThirdPlaceGame();
        if(thirdPlaceGame != null && thirdPlaceGame.getWinner() != null)
            thirdPlaceGame.getWinner().setPlacement(3);
        else if(schedule.getThirdFromStandings() != null)
            schedule.getThirdFromStandings().setPlacement(3);
        else if(thirdPlaceGame == null && schedule.getPlayoffPlayerCount() == 3)
        {
            // With 3 playoff spots, whoever loses the only game before the final finishes third.
            Game opening = schedule.getPlayoffRounds().get(0).getGames().get(0);
            if(opening.getWinner() != null) loserOf(opening).setPlacement(3);
        }
    }

    private static Player loserOf(Game game)
    {
        return game.getWinner() == game.getPlayerA() ? game.getPlayerB() : game.getPlayerA();
    }
}
