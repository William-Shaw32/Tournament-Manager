package data_classes;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * This class represents a game between two players
 * Playoff games resolve their players from seeds or the winners of earlier games
 * @author William Shaw
 */
public class Game
{
    private Player playerA;
    private Player playerB;
    private Slot slotA;
    private Slot slotB;
    private Player winner;
    private boolean played;
    private boolean thirdPlace;
    private Integer scoreA;
    private Integer scoreB;
    private boolean discounted;
    private long playOrder;
    /** Counts games as they are played, since a reopened round is played later than its place in the schedule. */
    private static final AtomicLong GAMES_PLAYED = new AtomicLong();

    /**
     * This class represents a seed or the winner of an earlier playoff game
     */
    public static class Slot
    {
        private int seed;
        private Game source;
        private boolean useLoser;
        private List<Player> rankings;

        /**
         * Constructor for a seeded position
         * @param seed The original seed number
         * @param rankings The players assigned when playoffs start
         */
        public Slot(int seed, List<Player> rankings)
        {
            this.seed = seed;
            this.rankings = rankings;
        }

        /**
         * Constructor for the winner of an earlier game
         * @param source The game whose winner advances
         */
        public Slot(Game source)
        {
            this.source = source;
        }

        /**
         * Constructor for a winner or loser advancing from an earlier game
         * @param source The earlier game
         * @param useLoser True to take the losing player for the third place game
         */
        public Slot(Game source, boolean useLoser)
        {
            this.source = source;
            this.useLoser = useLoser;
        }

        /**
         * Gets the player currently occupying this position
         * @return The player, or null if the position is undetermined
         */
        public Player getPlayer()
        {
            if(source != null)
            {
                if(source.winner == null || !useLoser)
                    return source.winner;
                return source.winner == source.getPlayerA() ? source.getPlayerB() : source.getPlayerA();
            }
            if(rankings.size() < seed)
                return null;
            return rankings.get(seed - 1);
        }

        /**
         * Gets the earlier game feeding this bracket position
         * @return The source game, or null for a seeded position
         */
        public Game getSourceGame()
        {
            return source;
        }

        /** Returns the assigned seed number, or zero for a slot fed by another game. */
        public int getSeed()
        {
            return seed;
        }

        /**
         * Gets the name or placeholder displayed for this position
         * @return A player name, seed label, or TBD
         */
        public String getName()
        {
            Player player = getPlayer();
            if(player != null)
                return player.getName();
            if(source != null)
                return "TBD";
            return "Seed " + seed;
        }
    }

    /**
     * Constructor for a round robin game
     * @param playerA Player A
     * @param playerB Player B
     */
    public Game(Player playerA, Player playerB)
    {
        if(Math.random() < 0.5)
        {
            this.playerA = playerA;
            this.playerB = playerB;
        }
        else
        {
            this.playerA = playerB;
            this.playerB = playerA;
        }
    }

    /**
     * Constructor for a playoff game
     * @param slotA The first bracket position
     * @param slotB The second bracket position
     */
    public Game(Slot slotA, Slot slotB)
    {
        this.slotA = slotA;
        this.slotB = slotB;
    }

    /**
     * Constructor for a playoff game with an explicit third place designation
     * @param slotA The first bracket position
     * @param slotB The second bracket position
     * @param thirdPlace True for the bronze game rather than a championship elimination game
     */
    public Game(Slot slotA, Slot slotB, boolean thirdPlace)
    {
        this(slotA, slotB);
        this.thirdPlace = thirdPlace;
    }

    /**
     * Checks whether this is the third place game
     * @return True for the bronze game
     */
    public boolean isThirdPlace()
    {
        return thirdPlace;
    }

    /**
     * Getter for player A
     * @return Player A, or null if undetermined
     */
    public Player getPlayerA() { return slotA == null ? playerA : slotA.getPlayer(); }

    /**
     * Getter for player B
     * @return Player B, or null if undetermined
     */
    public Player getPlayerB() { return slotB == null ? playerB : slotB.getPlayer(); }

    /**
     * Gets the first bracket position
     * @return The slot containing a seed or an earlier game's winner
     */
    public Slot getSlotA()
    {
        return slotA;
    }

    /**
     * Gets the second bracket position
     * @return The slot containing a seed or an earlier game's winner
     */
    public Slot getSlotB()
    {
        return slotB;
    }

    /**
     * Gets the recorded winner
     * @return The winner, or null if the game has not finished
     */
    public Player getWinner()
    {
        return winner;
    }

    /**
     * Checks whether this is a playoff game
     * @return True for a playoff game
     */
    public boolean isPlayoff() { return slotA != null; }

    /**
     * Checks whether both players have been determined
     * @return True if the game can be played or reordered
     */
    public boolean isReady() { return getPlayerA() != null && getPlayerB() != null; }

    /**
     * Checks whether this game can still be moved. Its whole round must also have its players, which
     * Schedule.arePlayersKnown checks.
     * @return True if the game has not been played
     */
    public boolean canReorder()
    {
        return !played;
    }

    /**
     * Getter for played
     * @return True if the game has already been played
     */
    public boolean getPlayed() { return played; }

    public boolean isDiscounted() { return discounted; }
    public boolean countsForStandings() { return played && !discounted && !isPlayoff(); }
    public Integer getScoreA() { return scoreA; }
    public Integer getScoreB() { return scoreB; }

    /** A preview copy: discounting never mutates the original game before confirmation. */
    Game discountedCopy()
    {
        if(!played || isPlayoff()) throw new IllegalStateException("Only played preliminary games can be discounted");
        Game copy = new Game(playerA, playerB);
        copy.playerA = playerA;
        copy.playerB = playerB;
        copy.winner = winner;
        copy.played = true;
        copy.scoreA = scoreA;
        copy.scoreB = scoreB;
        copy.discounted = true;
        copy.playOrder = playOrder;
        return copy;
    }

    /** Scores correspond to the game's displayed A/B order. */
    public void finish(int scoreA, int scoreB)
    {
        if(played || !isReady() || scoreA < 0 || scoreB < 0 || scoreA == scoreB)
            throw new IllegalArgumentException("A game requires two nonnegative, untied scores and must be unplayed");
        this.scoreA = scoreA;
        this.scoreB = scoreB;
        finish(scoreA > scoreB ? getPlayerA() : getPlayerB());
    }

    /**
     * Marks the game as played
     */
    public void markPlayed()
    {
        played = true;
        playOrder = GAMES_PLAYED.incrementAndGet();
    }

    /** When this game was played relative to every other, higher being later, or 0 if it has not been played. */
    long getPlayOrder() { return playOrder; }

    /**
     * Records the winner so later playoff games can resolve their players
     * @param winner The player who won this game
     */
    public void finish(Player winner)
    {
        this.winner = winner;
        markPlayed();
    }

    /**
     * Gets the display text used by the schedule list view
     * @return The player names or placeholders separated by VS
     */
    @Override
    public String toString()
    {
        if(isPlayoff())
            return slotA.getName() + " VS " + slotB.getName();
        return playerA.getName() + " VS " + playerB.getName();
    }
}
