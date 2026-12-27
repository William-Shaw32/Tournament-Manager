package model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Maximum-cardinality matching in a general graph, using Edmonds' blossom contraction. */
final class PerfectMatching
{
    private final List<List<Integer>> edges;
    // Each vertex's partner, its parent in the search, and the base of the odd cycle it was folded into.
    private final int[] mate, parent, base, queue;
    private final boolean[] used, blossom;

    PerfectMatching(List<List<Integer>> edges)
    {
        this.edges = edges;
        int n = edges.size();
        mate = new int[n];
        parent = new int[n];
        base = new int[n];
        queue = new int[n];
        used = new boolean[n];
        blossom = new boolean[n];
        Arrays.fill(mate, -1);
    }

    static List<List<Integer>> graph(int size)
    {
        List<List<Integer>> graph = new ArrayList<>();
        for(int i = 0; i < size; i++) graph.add(new ArrayList<>());
        return graph;
    }

    static void connect(List<List<Integer>> graph, int a, int b)
    {
        graph.get(a).add(b);
        graph.get(b).add(a);
    }

    /**
     * Whether every vertex can be given a partner. Each one without a partner looks for a path to another, and
     * swapping the pairs along that path matches both.
     */
    boolean exists()
    {
        if(mate.length % 2 != 0) return false;
        int matched = 0;
        for(int root = 0; root < mate.length; root++)
        {
            if(mate[root] != -1) continue;
            int end = augmentingPath(root);
            if(end == -1) continue;
            matched += 2;
            while(end != -1)
            {
                int previous = parent[end];
                int next = previous == -1 ? -1 : mate[previous];
                mate[end] = previous;
                if(previous != -1) mate[previous] = end;
                end = next;
            }
        }
        return matched == mate.length;
    }

    /** Partner after a successful matching, used to recover selected pairings. */
    int partner(int vertex) { return mate[vertex]; }

    /** Finds where the paths from two vertices back to the root first meet. */
    private int commonBase(int a, int b)
    {
        boolean[] ancestors = new boolean[mate.length];
        while(true)
        {
            a = base[a];
            ancestors[a] = true;
            if(mate[a] == -1) break;
            a = parent[mate[a]];
        }
        while(true)
        {
            b = base[b];
            if(ancestors[b]) return b;
            b = parent[mate[b]];
        }
    }

    /** Marks one side of an odd cycle, and links it across the edge that closed the cycle. */
    private void markPath(int vertex, int root, int child)
    {
        while(base[vertex] != root)
        {
            blossom[base[vertex]] = blossom[base[mate[vertex]]] = true;
            parent[vertex] = child;
            child = mate[vertex];
            vertex = parent[mate[vertex]];
        }
    }

    /**
     * Searches outward from a vertex without a partner for another like it, folding odd cycles into a single base
     * @return The far end of the path, or -1 when there is none
     */
    private int augmentingPath(int root)
    {
        Arrays.fill(used, false);
        Arrays.fill(parent, -1);
        for(int i = 0; i < base.length; i++) base[i] = i;
        int head = 0, tail = 0;
        queue[tail++] = root;
        used[root] = true;
        while(head < tail)
        {
            int vertex = queue[head++];
            for(int other : edges.get(vertex))
            {
                if(base[vertex] == base[other] || mate[vertex] == other) continue;
                // This edge closes an odd cycle, so fold the whole cycle into its base.
                if(other == root || (mate[other] != -1 && parent[mate[other]] != -1))
                {
                    int common = commonBase(vertex, other);
                    Arrays.fill(blossom, false);
                    markPath(vertex, common, other);
                    markPath(other, common, vertex);
                    for(int i = 0; i < base.length; i++)
                        if(blossom[base[i]])
                        {
                            base[i] = common;
                            if(!used[i])
                            {
                                used[i] = true;
                                queue[tail++] = i;
                            }
                        }
                }
                else if(parent[other] == -1)
                {
                    parent[other] = vertex;
                    if(mate[other] == -1) return other;
                    int partner = mate[other];
                    used[partner] = true;
                    queue[tail++] = partner;
                }
            }
        }
        return -1;
    }
}
