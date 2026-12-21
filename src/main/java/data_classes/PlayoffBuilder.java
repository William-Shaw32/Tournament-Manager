package data_classes;

import java.util.ArrayList;
import java.util.List;

/**
 * This class constructs seeded playoff rounds using recursive bracket expansion
 * Empty seed positions advance their opponents without creating a scheduled game
 * @author William Shaw
 */
public class PlayoffBuilder
{
    private int numAdvancing;
    private List<Player> rankings;
    private boolean thirdPlaceGame;

    /**
     * Constructor
     * @param numAdvancing The number of qualifying players
     * @param rankings The shared seed assignments filled when playoffs start
     */
    public PlayoffBuilder(int numAdvancing, List<Player> rankings)
    {
        this(numAdvancing, rankings, false);
    }

    /**
     * Constructor for a bracket with an optional third place game
     * @param numAdvancing The number of qualifying players
     * @param rankings The shared seed assignments filled when playoffs start
     * @param thirdPlaceGame Whether the semifinal losers should play for third place
     */
    public PlayoffBuilder(int numAdvancing, List<Player> rankings, boolean thirdPlaceGame)
    {
        this.numAdvancing = numAdvancing;
        this.rankings = rankings;
        this.thirdPlaceGame = thirdPlaceGame && numAdvancing >= 4;
    }

    /**
     * Builds each elimination round and its fixed winner connections
     * Games are listed from the top of the bracket to the bottom, except that third place comes before the final
     * @return The playoff rounds in play order
     */
    public ArrayList<Schedule.Round> build()
    {
        ArrayList<Schedule.Round> rounds = new ArrayList<>();
        if(numAdvancing < 2)
            return rounds;
        int capacity = 2;
        while(capacity < numAdvancing)
            capacity = Math.multiplyExact(capacity, 2);
        ArrayList<Game.Slot> slots = new ArrayList<>();
        for(int seed : createSeedOrder(capacity))
            slots.add(seed <= numAdvancing ? new Game.Slot(seed, rankings) : null);
        int playoffRound = 1;
        while(slots.size() > 1)
        {
            ArrayList<Game> games = new ArrayList<>();
            ArrayList<Game.Slot> nextSlots = new ArrayList<>();
            boolean complete = true;
            for(int i = 0; i < slots.size(); i += 2)
            {
                Game.Slot a = slots.get(i);
                Game.Slot b = slots.get(i + 1);
                if(a == null || b == null)
                {
                    complete = false;
                    nextSlots.add(a == null ? b : a);
                    continue;
                }
                Game game = new Game(a, b);
                games.add(game);
                nextSlots.add(new Game.Slot(game));
            }
            String name = "Playoff Round " + playoffRound;
            if(complete)
            {
                if(slots.size() == 8) name = "Quarterfinals";
                else if(slots.size() == 4) name = "Semifinals";
                else if(slots.size() == 2) name = "Final";
            }
            if(slots.size() == 2 && thirdPlaceGame)
            {
                // Keeps the bronze game first by default without changing the championship connections
                Game championship = games.get(0);
                Game bronze = new Game(new Game.Slot(championship.getSlotA().getSourceGame(), true),
                    new Game.Slot(championship.getSlotB().getSourceGame(), true), true);
                games.add(0, bronze);
                name = "Finals";
            }
            rounds.add(new Schedule.Round(name, true, games));
            slots = nextSlots;
            playoffRound++;
        }
        return rounds;
    }

    /**
     * Recursively expands seed positions while preserving expected later matchups
     * @param capacity A power of two
     * @return Seeds in bracket order from top to bottom
     */
    private ArrayList<Integer> createSeedOrder(int capacity)
    {
        ArrayList<Integer> seeds = new ArrayList<>();
        if(capacity == 2)
        {
            seeds.add(1);
            seeds.add(2);
            return seeds;
        }
        for(int seed : createSeedOrder(capacity / 2))
        {
            seeds.add(seed);
            seeds.add(capacity + 1 - seed);
        }
        return seeds;
    }
}
