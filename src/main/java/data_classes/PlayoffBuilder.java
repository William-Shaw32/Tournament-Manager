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

    /**
     * Constructor
     * @param numAdvancing The number of qualifying players
     * @param rankings The shared seed assignments filled when playoffs start
     */
    public PlayoffBuilder(int numAdvancing, List<Player> rankings)
    {
        this.numAdvancing = numAdvancing;
        this.rankings = rankings;
    }

    /**
     * Builds each elimination round and its fixed winner connections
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
        int knockout = 1;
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
            String name = "Knockout Round " + knockout;
            if(complete)
            {
                if(slots.size() == 8) name = "Quarterfinals";
                else if(slots.size() == 4) name = "Semifinals";
                else if(slots.size() == 2) name = "Final";
            }
            rounds.add(new Schedule.Round(name, true, games));
            slots = nextSlots;
            knockout++;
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
