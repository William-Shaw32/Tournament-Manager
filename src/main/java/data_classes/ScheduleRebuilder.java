package data_classes;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Collections;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/** Replaces unplayed preliminary games, retaining completed objects/results and their rounds. */
public final class ScheduleRebuilder
{
    private ScheduleRebuilder() {}

    public static Schedule rebuild(List<Player> roster, Schedule previous, int gamesEach)
    {
        return rebuild(roster, previous, gamesEach, ThreadLocalRandom.current());
    }

    /** Seedable generation for reproducible verification of random tie-breaking. */
    static Schedule rebuild(List<Player> roster, Schedule previous, int gamesEach, Random random)
    {
        if(!new ScheduleFeasibility(roster, previous).isFeasible(gamesEach))
            throw new IllegalArgumentException("The requested tournament length is not feasible");
        int n = roster.size();
        IdentityHashMap<Player, Integer> indices = new IdentityHashMap<>();
        for(int i = 0; i < n; i++) indices.put(roster.get(i), i);
        var oldRounds = previous.getRoundRobinRounds();
        int roundCount = gamesEach / (n - 1) + (gamesEach % (n - 1) == 0 ? 0 : 1);
        List<ArrayList<Game>> rounds = new ArrayList<>();
        int[] appearances = new int[n], last = new int[n];
        int sequence = 0;
        for(int round = 0; round < roundCount; round++)
        {
            boolean[][] played = new boolean[n][n];
            ArrayList<Game> history = new ArrayList<>();
            if(round < oldRounds.size())
                for(Game game : oldRounds.get(round).getGames())
                    if(game.getPlayed())
                    {
                        if(game.isDiscounted())
                        {
                            history.add(game);
                            continue;
                        }
                        int a = indices.get(game.getPlayerA()), b = indices.get(game.getPlayerB());
                        played[a][b] = played[b][a] = true;
                        history.add(game);
                        appearances[a]++; appearances[b]++;
                        last[a] = last[b] = ++sequence;
                    }
            int target = Math.min(n - 1, gamesEach - round * (n - 1));
            boolean[][] added = RoundCompletion.completion(played, target, random);
            if(added == null) throw new IllegalStateException("Feasibility and completion disagree");
            ArrayList<int[]> pending = new ArrayList<>();
            for(int a = 0; a < n; a++)
                for(int b = a + 1; b < n; b++) if(added[a][b]) pending.add(new int[] {a, b});
            // Like ScheduleBuilder, shuffle first so equal heuristic scores break randomly.
            Collections.shuffle(pending, random);
            // Same priorities as the original builder: fewest appearances, then longest rest.
            while(!pending.isEmpty())
            {
                int best = 0;
                for(int i = 1; i < pending.size(); i++)
                {
                    int[] candidate = pending.get(i), chosen = pending.get(best);
                    int count = appearances[candidate[0]] + appearances[candidate[1]];
                    int bestCount = appearances[chosen[0]] + appearances[chosen[1]];
                    if(count < bestCount || (count == bestCount &&
                        last[candidate[0]] + last[candidate[1]] < last[chosen[0]] + last[chosen[1]])) best = i;
                }
                int[] pair = pending.remove(best);
                history.add(new Game(roster.get(pair[0]), roster.get(pair[1])));
                appearances[pair[0]]++; appearances[pair[1]]++;
                last[pair[0]] = last[pair[1]] = ++sequence;
            }
            rounds.add(history);
        }
        // History-only rounds may outlive the active round count after withdrawal.
        for(int round = roundCount; round < oldRounds.size(); round++)
        {
            ArrayList<Game> history = new ArrayList<>();
            for(Game game : oldRounds.get(round).getGames())
                if(game.isDiscounted()) history.add(game);
            if(!history.isEmpty())
            {
                while(rounds.size() < round) rounds.add(new ArrayList<>());
                rounds.add(history);
            }
        }
        Schedule rebuilt = Schedule.fromRoundRobinRounds(rounds, n);
        rebuilt.inheritUnstartedPlayoffs(previous);
        if(rebuilt.getPlayoffPlayerCount() > n)
            rebuilt.setPlayoffs(n, previous.getThirdPlaceGame() != null);
        return rebuilt;
    }
}
