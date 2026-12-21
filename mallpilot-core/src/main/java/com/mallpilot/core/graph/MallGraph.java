package com.mallpilot.core.graph;

import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The floor graph as an adjacency list: for every node, the edges you can walk <em>out of</em> it.
 *
 * <p>Edges are directed. A corridor row in edges.csv ({@code bidirectional=true}) becomes two arcs,
 * an escalator row ({@code false}) becomes one, so Dijkstra can never route you up a down escalator.
 * Immutable after construction, so one instance can be shared by every request thread.
 */
public final class MallGraph {

    /** One directed step: from the owning node to {@code to}, taking {@code seconds}. */
    public record Arc(String to, int seconds) {
    }

    private final Map<String, MapNode> nodes;
    private final Map<String, List<Arc>> out;

    public MallGraph(MallData data) {
        Map<String, MapNode> nodeMap = new HashMap<>();
        Map<String, List<Arc>> adj = new HashMap<>();
        for (MapNode n : data.nodes()) {
            nodeMap.put(n.id(), n);
            adj.put(n.id(), new ArrayList<>());
        }
        for (MapEdge e : data.edges()) {
            adj.get(e.from()).add(new Arc(e.to(), e.walkSeconds()));
            if (e.bidirectional()) {
                adj.get(e.to()).add(new Arc(e.from(), e.walkSeconds()));
            }
        }
        adj.replaceAll((id, arcs) -> List.copyOf(arcs));
        this.nodes = Collections.unmodifiableMap(nodeMap);
        this.out = Collections.unmodifiableMap(adj);
    }

    public List<Arc> arcsFrom(String nodeId) {
        List<Arc> arcs = out.get(nodeId);
        if (arcs == null) {
            throw new IllegalArgumentException("unknown node " + nodeId);
        }
        return arcs;
    }

    public boolean contains(String nodeId) {
        return nodes.containsKey(nodeId);
    }

    public MapNode node(String nodeId) {
        MapNode n = nodes.get(nodeId);
        if (n == null) {
            throw new IllegalArgumentException("unknown node " + nodeId);
        }
        return n;
    }

    public int size() {
        return nodes.size();
    }
}
