package com.mallpilot.core.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Result of one Dijkstra run from a single source: the walking time to every reachable node, plus the
 * predecessor of each node on its shortest path.
 *
 * <p>Keeping predecessors is what lets the map draw the real route (along corridors, through the right
 * escalator) instead of a straight line between two stores.
 */
public final class ShortestPaths {

    private final String source;
    private final Map<String, Integer> dist;
    private final Map<String, String> prev;

    ShortestPaths(String source, Map<String, Integer> dist, Map<String, String> prev) {
        this.source = source;
        this.dist = Collections.unmodifiableMap(dist);
        this.prev = Collections.unmodifiableMap(prev);
    }

    public String source() {
        return source;
    }

    /** Walking seconds from the source, or empty if the target cannot be reached (e.g. only a wrong-way escalator). */
    public OptionalInt secondsTo(String target) {
        Integer d = dist.get(target);
        return d == null ? OptionalInt.empty() : OptionalInt.of(d);
    }

    /**
     * The node ids from source to target, both included. Built by walking predecessors backwards from the
     * target, then reversing. Empty list if unreachable.
     */
    public List<String> pathTo(String target) {
        if (!dist.containsKey(target)) {
            return List.of();
        }
        List<String> path = new ArrayList<>();
        for (String at = target; at != null; at = prev.get(at)) {
            path.add(at);
        }
        Collections.reverse(path);
        return List.copyOf(path);
    }
}
