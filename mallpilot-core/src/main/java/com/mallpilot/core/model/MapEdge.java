package com.mallpilot.core.model;

/**
 * A walkable connection between two nodes.
 *
 * @param walkSeconds   measured walking time (rough estimate until the on-site check on 2026-12-12)
 * @param bidirectional true for corridors; false for escalators, which only go one way
 */
public record MapEdge(String from, String to, int walkSeconds, boolean bidirectional) {
}
