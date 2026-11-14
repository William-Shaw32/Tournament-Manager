package data_classes;

import java.util.List;

/** Exact feasibility of a single simple round with fixed played pairings. */
final class RoundCompletion
{
    private RoundCompletion() {}

    static boolean isFeasible(boolean[][] played, int target)
    {
        int n = played.length;
        if(target < 0 || target >= n || (long)n * target % 2 != 0) return false;
        int[] need = new int[n];
        int slots = 0;
        for(int a = 0; a < n; a++)
        {
            int count = 0;
            for(int b = 0; b < n; b++) if(played[a][b]) count++;
            need[a] = target - count;
            if(need[a] < 0) return false;
            slots += need[a];
        }
        if(slots == 0) return true;
        if(target == n - 1) return true;
        int available = 0;
        for(int a = 0; a < n; a++)
        {
            int opponents = 0;
            for(int b = 0; b < n; b++)
                if(a != b && !played[a][b] && need[b] > 0) opponents++;
            if(need[a] > opponents || need[a] > slots - need[a]) return false;
            for(int b = a + 1; b < n; b++)
                if(!played[a][b] && need[a] > 0 && need[b] > 0) available++;
        }

        // For each available pair, two endpoint nodes are joined together.
        // An unused pair matches its endpoints to each other. A selected pair
        // matches BOTH endpoints to one requirement slot of their own player.
        // Thus a perfect matching exists exactly when all requirements fit.
        List<List<Integer>> graph = PerfectMatching.graph(slots + 2 * available);
        int[] offset = new int[n];
        for(int a = 1; a < n; a++) offset[a] = offset[a - 1] + need[a - 1];
        int node = slots;
        for(int a = 0; a < n; a++)
            for(int b = a + 1; b < n; b++)
                if(!played[a][b] && need[a] > 0 && need[b] > 0)
                {
                    int left = node++, right = node++;
                    PerfectMatching.connect(graph, left, right);
                    for(int i = 0; i < need[a]; i++)
                        PerfectMatching.connect(graph, left, offset[a] + i);
                    for(int i = 0; i < need[b]; i++)
                        PerfectMatching.connect(graph, right, offset[b] + i);
                }
        return new PerfectMatching(graph).exists();
    }
}
