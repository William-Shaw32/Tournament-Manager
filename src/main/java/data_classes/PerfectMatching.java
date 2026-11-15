package data_classes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Maximum-cardinality matching in a general graph, using Edmonds' blossom contraction. */
final class PerfectMatching
{
    private final List<List<Integer>> edges;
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
