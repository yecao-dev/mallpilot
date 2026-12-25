package com.mallpilot.core.model;

/** What a point on the floor graph is. Stores are nodes too, so routes end exactly at a store's door. */
public enum NodeType {
    STORE, ESCALATOR, ELEVATOR, ENTRANCE, CORRIDOR,
    /** A label on the map (a department store, a court). Nothing connects to it, so routes never use it. */
    LANDMARK
}
