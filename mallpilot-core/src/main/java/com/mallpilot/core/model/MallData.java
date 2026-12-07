package com.mallpilot.core.model;

import java.util.List;

/** Everything loaded from data/&lt;mall&gt;/*.csv. Small enough to keep fully in memory. */
public record MallData(List<MapNode> nodes, List<MapEdge> edges, List<Store> stores) {
}
