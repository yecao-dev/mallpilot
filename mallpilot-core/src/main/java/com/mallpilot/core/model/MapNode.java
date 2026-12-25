package com.mallpilot.core.model;

/**
 * A point on the floor graph.
 *
 * @param id    e.g. F1-C03 (corridor), F2-ESC-N-UP (escalator), S03 (store); the floor prefix makes routes easy to debug
 * @param floor 1, 2 or 3
 * @param x     SVG x coordinate we drew ourselves (not copied from the official map)
 * @param y     SVG y coordinate
 */
public record MapNode(String id, int floor, int x, int y, NodeType type) {
}
