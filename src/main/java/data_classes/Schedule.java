package data_classes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * This class represents a schedule containing rounds of different sizes
 * Round robin and playoff rounds share the same ordering and navigation
 * @author William Shaw
 */
public class Schedule
{
    private ArrayList<Round> rounds = new ArrayList<>();
    private ArrayList<Player> rankings = new ArrayList<>();
    private int numGamesInFullRound;
    private boolean playoffsStarted;

    /**
     * This class holds the games and title belonging to a single round
     */
    public static class Round
    {
        private String name;
        private boolean playoff;
        private ArrayList<Game> games;

        /**
         * Constructor
         * @param name The round title
         * @param playoff True for elimination rounds
         * @param games The games in play order
         */
        public Round(String name, boolean playoff, ArrayList<Game> games)
        {
            this.name = name;
            this.playoff = playoff;
            this.games = games;
        }

        /**
         * Gets the round title for the bracket viewer
         * @return The round title
         */
        public String getName()
        {
            return name;
        }

        /**
         * Gets a copy of the games without exposing their mutable play order
         * @return The games belonging to this round
         */
        public ArrayList<Game> getGames()
        {
            return new ArrayList<>(games);
        }
    }

    /**
     * Constructor for a schedule without round robin games
     */
    public Schedule() {}

    /**
     * Constructor called by the round robin schedule builder
     * @param games The generated games
     * @param numGamesInFullRound The number of games in a complete round robin
     */
    public Schedule(ArrayList<Game> games, int numGamesInFullRound)
    {
        this.numGamesInFullRound = numGamesInFullRound;
        int roundCount = (games.size() + numGamesInFullRound - 1) / numGamesInFullRound;
        for(int i = 0; i < games.size(); i += numGamesInFullRound)
        {
            ArrayList<Game> roundGames = new ArrayList<>(games.subList(i, Math.min(i + numGamesInFullRound, games.size())));
            rounds.add(new Round(roundRobinName(rounds.size(), roundCount), false, roundGames));
        }
    }

    /**
     * Names a round robin round. A schedule with a single round has no need to number it.
     * @param index The round's position among the round robin rounds, from 0
     * @param roundCount How many round robin rounds the schedule has
     * @return "Round Robin" for the only round, otherwise "Round Robin" and its number
     */
    static String roundRobinName(int index, int roundCount)
    {
        return roundCount == 1 ? "Round Robin" : "Round Robin " + (index + 1);
    }

    /** Creates preliminary rounds explicitly so completed games retain their round. */
    static Schedule fromRoundRobinRounds(List<ArrayList<Game>> games, int playerCount)
    {
        Schedule result = new Schedule();
        result.numGamesInFullRound = Math.multiplyExact(playerCount, playerCount - 1) / 2;
        for(ArrayList<Game> round : games)
            result.rounds.add(new Round(roundRobinName(result.rounds.size(), games.size()), false,
                new ArrayList<>(round)));
        return result;
    }

    /** Read-only withdrawal preview: retain discounted results as history, drop future fixtures. */
    public Schedule withoutPlayer(Player departing)
    {
        if(playoffsStarted) throw new IllegalStateException("Cannot withdraw after playoffs start");
        Schedule preview = new Schedule();
        preview.numGamesInFullRound = numGamesInFullRound;
        for(Round round : rounds)
        {
            if(round.playoff) continue;
            ArrayList<Game> games = new ArrayList<>();
            for(Game game : round.games)
            {
                if(game.isDiscounted()) games.add(game);
                else if(game.getPlayerA() == departing || game.getPlayerB() == departing)
                {
                    if(game.getPlayed()) games.add(game.discountedCopy());
                }
                else games.add(game);
            }
            preview.rounds.add(new Round(round.name, false, games));
        }
        preview.inheritUnstartedPlayoffs(this);
        return preview;
    }

    /** Completed matches still contributing to this tournament's standings/length. */
    public int getCountedGamesPlayed()
    {
        int count = 0;
        for(Round round : rounds)
            if(!round.playoff)
                for(Game game : round.games) if(game.countsForStandings()) count++;
        return count;
    }

    /** Carries the existing unstarted bracket into a rebuilt preliminary schedule. */
    void inheritUnstartedPlayoffs(Schedule previous)
    {
        if(playoffsStarted || previous.playoffsStarted || hasPlayoffs())
            throw new IllegalStateException("Only an unstarted bracket can be carried into a new schedule");
        // Existing seed slots reference this list. Keep that binding so startPlayoffs
        // resolves the retained games using the standings at the end of preliminary play.
        rankings = previous.rankings;
        for(Round round : previous.rounds)
            if(round.playoff)
                rounds.add(new Round(round.name, true, new ArrayList<>(round.games)));
    }

    /** First unfinished game from an index, or the end-of-schedule index. */
    public int nextUnplayedIndex(int from)
    {
        int index = Math.max(0, from);
        Game game;
        while((game = getGame(index)) != null && game.getPlayed()) index++;
        return index;
    }

    /**
     * Rebuilds only the playoff rounds while keeping preliminary games intact
     * @param numAdvancing The number of qualifying players
     */
    public void setPlayoffs(int numAdvancing)
    {
        setPlayoffs(numAdvancing, false);
    }

    /**
     * Checks whether a tournament can offer a third place game. Playoff spots count the players who can still
     * win, so with 2 spots the third place game is between the next two in the standings, or the next two seeds
     * when there is no round robin.
     * @param playoffSpots The number of qualifying players
     * @param numPlayers The number of players in the tournament
     * @return True if the third place game can be chosen
     */
    public static boolean offersThirdPlaceGame(int playoffSpots, int numPlayers)
    {
        return playoffSpots >= 4 || (playoffSpots == 2 && numPlayers >= 4);
    }

    /**
     * Trims an unstarted bracket after the roster shrinks, dropping spots and a third place game that the
     * remaining players cannot fill
     * @param numPlayers The number of players now in the round robin
     */
    public void fitPlayoffsTo(int numPlayers)
    {
        int spots = Math.min(getPlayoffPlayerCount(), numPlayers);
        setPlayoffs(spots, getThirdPlaceGame() != null && offersThirdPlaceGame(spots, numPlayers));
    }

    /**
     * Rebuilds playoff rounds with the confirmed third place preference
     * @param numAdvancing The number of qualifying players
     * @param thirdPlaceGame Whether to include a third place game, which offersThirdPlaceGame must allow
     */
    public void setPlayoffs(int numAdvancing, boolean thirdPlaceGame)
    {
        if(playoffsStarted)
            return;
        // Preserves existing games and their play order when the qualifying count is unchanged
        if(numAdvancing == getPlayoffPlayerCount())
        {
            if(PlayoffBuilder.fitsThirdPlaceGame(numAdvancing))
                updateThirdPlaceGame(thirdPlaceGame);
            return;
        }
        rounds.removeIf(round -> round.playoff);
        rankings.clear();
        if(numAdvancing < 2)
            return;
        rounds.addAll(new PlayoffBuilder(numAdvancing, rankings, thirdPlaceGame).build());
    }

    /**
     * This function changes only the third place game while preserving the rest of the bracket
     * A newly added bronze game comes before the final without changing an existing manual order
     * @param thirdPlaceGame Whether to include a third place game
     */
    private void updateThirdPlaceGame(boolean thirdPlaceGame)
    {
        Round finalRound = rounds.get(rounds.size() - 1);
        Game bronze = getThirdPlaceGame();
        if(thirdPlaceGame && bronze == null)
        {
            finalRound.games.add(0, PlayoffBuilder.createThirdPlaceGame(getChampionshipGame(), rankings));
        }
        else if(!thirdPlaceGame && bronze != null)
            finalRound.games.remove(bronze);
        finalRound.name = thirdPlaceGame ? "Finals" : "Final";
    }

    /**
     * Assigns seeds once and locks the bracket when playoffs begin
     * @param players Players in qualifying order
     */
    public void startPlayoffs(List<Player> players)
    {
        if(playoffsStarted)
            return;
        rankings.addAll(players);
        playoffsStarted = true;
    }

    /**
     * Finds a playoff round whose players have just become known, so its games can be put in order.
     * The first one waits for the playoffs to start, since the seeds can still change before then.
     * The final round keeps its own order, with the third place game before the final.
     * @return The round index, or -1 when no playoff round is about to begin
     */
    public int getPlayoffRoundToOrder()
    {
        if(!playoffsStarted) return -1;
        for(int i = 0; i < rounds.size(); i++)
        {
            Round round = rounds.get(i);
            if(round.games.stream().allMatch(Game::getPlayed)) continue;
            // Only a playoff round that follows finished games, and has not begun itself, can be ordered.
            boolean begun = round.games.stream().anyMatch(Game::getPlayed);
            return round.playoff && !begun && i > 0 && i < rounds.size() - 1 ? i : -1;
        }
        return -1;
    }

    /**
     * Orders a playoff round about to begin with the same heuristic as the round robin: the fewest games
     * played, then the longest rest, each summed over both players. Exact ties follow the bracket.
     * A game with someone from the game just played never goes first when another can. Who plays whom does
     * not change.
     * @param roundIndex The round from getPlayoffRoundToOrder
     */
    public void orderPlayoffRound(int roundIndex)
    {
        List<Game> history = new ArrayList<>();
        for(Round round : rounds)
            for(Game game : round.games)
                if(game.getPlayed()) history.add(game);
        history.sort(Comparator.comparingLong(Game::getPlayOrder));
        Map<Player, Integer> gamesPlayed = new IdentityHashMap<>(), lastPlayed = new IdentityHashMap<>();
        for(int i = 0; i < history.size(); i++)
        {
            Game game = history.get(i);
            for(Player player : new Player[] {game.getPlayerA(), game.getPlayerB()})
            {
                // A discounted game no longer counts toward games each, but it was still tiring to play.
                if(!game.isDiscounted()) gamesPlayed.merge(player, 1, Integer::sum);
                lastPlayed.put(player, i + 1);
            }
        }

        ArrayList<Game> games = rounds.get(roundIndex).games;
        Map<Game, List<Player>> players = new IdentityHashMap<>();
        for(Game game : games)
            players.put(game, List.of(game.getPlayerA(), game.getPlayerB()));
        // The round is still in bracket order, which a stable sort keeps for exact ties.
        games.sort(Comparator
            .comparingInt((Game game) -> sum(players.get(game), gamesPlayed))
            .thenComparingInt(game -> sum(players.get(game), lastPlayed)));
        for(int i = 0; i < games.size(); i++)
        {
            boolean justPlayed = players.get(games.get(i)).stream()
                .anyMatch(player -> lastPlayed.getOrDefault(player, 0) == history.size());
            if(justPlayed) continue;
            games.add(0, games.remove(i));
            return;
        }
    }

    private static int sum(List<Player> players, Map<Player, Integer> values)
    {
        return players.stream().mapToInt(player -> values.getOrDefault(player, 0)).sum();
    }

    /**
     * Gets a game by its index across all rounds
     * @param index The game index
     * @return The game, or null when no game exists at that index
     */
    public Game getGame(int index)
    {
        if(index < 0)
            return null;
        for(Round round : rounds)
        {
            if(index < round.games.size())
                return round.games.get(index);
            index -= round.games.size();
        }
        return null;
    }

    /**
     * Gets the games displayed on one page
     * @param roundIndex The round index
     * @return A copy of the games in that round
     */
    public ArrayList<Game> getGamesInRound(int roundIndex)
    {
        if(roundIndex < 0 || roundIndex >= rounds.size())
            return new ArrayList<>();
        return new ArrayList<>(rounds.get(roundIndex).games);
    }

    /**
     * Gets the first global game index of a round
     * @param roundIndex The round index
     * @return The number of games in preceding rounds
     */
    public int getRoundStartIndex(int roundIndex)
    {
        int start = 0;
        for(int i = 0; i < roundIndex && i < rounds.size(); i++)
            start += rounds.get(i).games.size();
        return start;
    }

    /**
     * Finds the round containing a game
     * @param gameIndex The global game index
     * @return The round index, or -1 if the game does not exist
     */
    public int getRoundIndex(int gameIndex)
    {
        if(gameIndex < 0)
            return -1;
        for(int i = 0; i < rounds.size(); i++)
        {
            if(gameIndex < rounds.get(i).games.size())
                return i;
            gameIndex -= rounds.get(i).games.size();
        }
        return -1;
    }

    /**
     * Checks whether every game in a round has its players. A playoff round cannot be reordered before then,
     * since it is ordered by rest as soon as they are known.
     * @param round The games in one round
     */
    public static boolean arePlayersKnown(List<Game> round)
    {
        return round.stream().allMatch(Game::isReady);
    }

    /**
     * Changes the play order within a round without changing bracket connections
     * @param oldIndex The original global index
     * @param newIndex The insertion index before removal
     */
    public void changeGameIndex(int oldIndex, int newIndex)
    {
        int roundIndex = getRoundIndex(oldIndex);
        if(roundIndex < 0)
            return;
        int start = getRoundStartIndex(roundIndex);
        ArrayList<Game> games = rounds.get(roundIndex).games;
        if(newIndex < start || newIndex > start + games.size())
            return;
        Game game = games.get(oldIndex - start);
        if(!game.canReorder() || !arePlayersKnown(games))
            return;
        if(newIndex > oldIndex)
            newIndex--;
        games.remove(oldIndex - start);
        games.add(newIndex - start, game);
    }

    /**
     * Gets the title of a round
     * @param index The round index
     * @return The round title
     */
    public String getRoundName(int index) { return rounds.get(index).name; }

    /**
     * Gets the number of rounds
     * @return The number of rounds
     */
    public int getNumRounds() { return rounds.size(); }

    /** Gets preliminary rounds in order, excluding the playoff bracket. */
    public ArrayList<Round> getRoundRobinRounds()
    {
        ArrayList<Round> preliminary = new ArrayList<>();
        for(Round round : rounds)
            if(!round.playoff) preliminary.add(round);
        return preliminary;
    }

    /**
     * Gets the original round robin size for terminal tools
     * @return Games in a complete round robin
     */
    public int getNumGamesInFullRound() { return numGamesInFullRound; }

    /**
     * Counts games which have not been played
     * @return The number of remaining games
     */
    public int getNumGamesRemaining()
    {
        int remaining = 0;
        for(Round round : rounds)
            for(Game game : round.games)
                if(!game.getPlayed()) remaining++;
        return remaining;
    }

    /**
     * Checks whether playoffs have started
     * @return True once seeds have been assigned
     */
    public boolean playoffsStarted() { return playoffsStarted; }

    /**
     * Checks whether a player still has an unplayed playoff game, including third place
     * @param player The player whose remaining games are being checked
     * @return True if the player still has a scheduled playoff appearance
     */
    public boolean hasRemainingPlayoffGame(Player player)
    {
        for(Round round : rounds)
        {
            if(!round.playoff)
                continue;
            for(Game game : round.games)
                if(!game.getPlayed() && (game.getPlayerA() == player || game.getPlayerB() == player))
                    return true;
        }
        return false;
    }

    /**
     * Checks whether a playoff bracket has been generated
     * @return True if the schedule contains elimination rounds
     */
    public boolean hasPlayoffs()
    {
        for(Round round : rounds)
            if(round.playoff)
                return true;
        return false;
    }

    /**
     * Gets only elimination rounds for the read-only bracket viewer
     * @return Playoff rounds from the opening round through the final
     */
    public ArrayList<Round> getPlayoffRounds()
    {
        ArrayList<Round> playoffRounds = new ArrayList<>();
        for(Round round : rounds)
            if(round.playoff)
                playoffRounds.add(round);
        return playoffRounds;
    }

    /**
     * Gets the qualifying count from the generated bracket rather than pending spinner edits
     * @return The number of playoff players, or 0 if no bracket exists
     */
    public int getPlayoffPlayerCount()
    {
        int games = 0;
        for(Round round : rounds)
            if(round.playoff)
                for(Game game : round.games)
                    if(!game.isThirdPlace())
                        games++;
        return games == 0 ? 0 : games + 1;
    }

    /**
     * Gets the championship independently of its editable position beside a third place game
     * @return The championship game, or null if no playoff bracket exists
     */
    /**
     * The first playoff round a bracket showing at most this many players begins with. A larger bracket
     * leaves out its opening rounds, which hold more players than fit.
     * @param maxPlayers The most players the bracket can show at once
     * @return The index among the playoff rounds, or 0 when every round fits
     */
    public int firstShownPlayoffRound(int maxPlayers)
    {
        int rounds = getPlayoffRounds().size();
        int shown = 0;
        while(rounds - shown > 0 && (1L << (rounds - shown)) > maxPlayers)
            shown++;
        return shown;
    }

    /**
     * Whether every playoff game before this round has been played, so the bracket from it onwards is settled
     * @param playoffRound The index among the playoff rounds
     */
    public boolean playoffRoundsPlayedBefore(int playoffRound)
    {
        List<Round> playoffs = getPlayoffRounds();
        for(int i = 0; i < Math.min(playoffRound, playoffs.size()); i++)
            for(Game game : playoffs.get(i).getGames())
                if(!game.getPlayed()) return false;
        return true;
    }

    public Game getChampionshipGame()
    {
        if(!hasPlayoffs())
            return null;
        Round finalRound = rounds.get(rounds.size() - 1);
        for(Game game : finalRound.games)
            if(!game.isThirdPlace())
                return game;
        return null;
    }

    /**
     * Gets the bronze game independently of its editable position in the finals round
     * @return The third place game, or null if it was not selected
     */
    public Game getThirdPlaceGame()
    {
        if(!hasPlayoffs())
            return null;
        Round finalRound = rounds.get(rounds.size() - 1);
        for(Game game : finalRound.games)
            if(game.isThirdPlace())
                return game;
        return null;
    }

    /**
     * Gets the player the round robin already placed third. With 2 playoff spots and no third place game,
     * nobody outside the final plays again, so the standings decide it once playoffs start.
     * @return The third place player, or null when a playoff game decides it or there are no standings
     */
    public Player getThirdFromStandings()
    {
        boolean hasRoundRobin = rounds.stream().anyMatch(round -> !round.playoff);
        if(!playoffsStarted || !hasRoundRobin || getPlayoffPlayerCount() != 2 || getThirdPlaceGame() != null
            || rankings.size() < 3)
            return null;
        return rankings.get(2);
    }

    /**
     * Clears the schedule and assigned seeds
     */
    public void clear()
    {
        rounds.clear();
        rankings.clear();
        playoffsStarted = false;
    }

    /**
     * Checks whether there are any rounds
     * @return True if there are no rounds
     */
    public boolean isEmpty() { return rounds.isEmpty(); }

    /**
     * Marks a game as played
     * @param index The global game index
     */
    public void markGamePlayed(int index) { getGame(index).markPlayed(); }

    /**
     * Prints all rounds for terminal inspection
     */
    public void printGames()
    {
        for(Round round : rounds)
        {
            System.out.println(round.name + ":");
            for(Game game : round.games) System.out.println(game);
        }
    }
}
