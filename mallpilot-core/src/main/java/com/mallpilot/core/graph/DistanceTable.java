package com.mallpilot.core.graph;

import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;

/**
 * All-pairs walking times between the places a route can start, stop or end (stores and entrances).
 *
 * <p>Precomputed once at startup by running Dijkstra from each of those nodes. The solver then asks
 * "how long from A to B?" thousands of times per plan, and each answer is a map lookup.
 * Any other source node (rare) is computed on demand and cached.
 */
public final class DistanceTable {

    private final MallGraph graph;
    private final Map<String, ShortestPaths> bySource = new ConcurrentHashMap<>();

    public DistanceTable(MallGraph graph, List<MapNode> nodes) {
        this.graph = graph;
        for (MapNode n : nodes) {
            if (n.type() == NodeType.STORE || n.type() == NodeType.ENTRANCE) {
                bySource.put(n.id(), Dijkstra.run(graph, n.id()));
            }
        }
    }

    public ShortestPaths from(String source) {
        return bySource.computeIfAbsent(source, s -> Dijkstra.run(graph, s));
    }

    public OptionalInt seconds(String from, String to) {
        return from(from).secondsTo(to);
    }

    public List<String> path(String from, String to) {
        return from(from).pathTo(to);
    }

    public MallGraph graph() {
        return graph;
    }
}
