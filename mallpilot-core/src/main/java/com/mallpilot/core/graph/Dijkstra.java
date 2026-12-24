package com.mallpilot.core.graph;

import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Single-source shortest paths on a directed graph with positive weights.
 *
 * <p>Classic "lazy deletion" version: instead of a decrease-key operation, we push a new queue entry
 * whenever a node gets a shorter distance and skip stale entries when they are popped.
 * O((V + E) log V); our mall has ~30 nodes, so one run takes microseconds.
 */
public final class Dijkstra {

    private Dijkstra() {
    }

    private record Entry(String node, int dist) {
    }

    public static ShortestPaths run(MallGraph graph, String source) {
        if (!graph.contains(source)) {
            throw new IllegalArgumentException("unknown node " + source);
        }
        Map<String, Integer> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        // Ties are broken by node id so the same input always draws the same route.
        PriorityQueue<Entry> pq = new PriorityQueue<>((a, b) ->
                a.dist() != b.dist() ? Integer.compare(a.dist(), b.dist()) : a.node().compareTo(b.node()));

        dist.put(source, 0);
        pq.add(new Entry(source, 0));
        while (!pq.isEmpty()) {
            Entry cur = pq.poll();
            if (cur.dist() > dist.get(cur.node())) {
                continue; // stale entry: we already found a shorter way here
            }
            for (MallGraph.Arc arc : graph.arcsFrom(cur.node())) {
                int nd = cur.dist() + arc.seconds();
                Integer old = dist.get(arc.to());
                if (old == null || nd < old) {
                    dist.put(arc.to(), nd);
                    prev.put(arc.to(), cur.node());
                    pq.add(new Entry(arc.to(), nd));
                }
            }
        }
        return new ShortestPaths(source, dist, prev);
    }
}
