package com.mallpilot.api.map;

import com.mallpilot.core.model.MallData;

import java.time.format.DateTimeFormatter;
import java.util.List;

/** What the frontend needs to draw both floors. Times are "HH:mm" strings so the browser needs no date library. */
public record MapResponse(String mall, String hoursDate, List<Node> nodes, List<Edge> edges, List<StoreInfo> stores) {

    public record Node(String id, int floor, int x, int y, String type) {
    }

    public record Edge(String from, String to, int walkSeconds, boolean bidirectional) {
    }

    public record StoreInfo(String id, String name, String category, int floor, String nodeId,
                            String open, String close, int defaultDwellMin) {
    }

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    public static MapResponse from(MallData data) {
        return new MapResponse(
                "Bellevue Square",
                "2026-12-12",
                data.nodes().stream().map(n -> new Node(n.id(), n.floor(), n.x(), n.y(), n.type().name())).toList(),
                data.edges().stream().map(e -> new Edge(e.from(), e.to(), e.walkSeconds(), e.bidirectional())).toList(),
                data.stores().stream().map(s -> new StoreInfo(s.id(), s.name(), s.category(), s.floor(), s.nodeId(),
                        s.openTime().format(HHMM), s.closeTime().format(HHMM), s.defaultDwellMin())).toList());
    }
}
