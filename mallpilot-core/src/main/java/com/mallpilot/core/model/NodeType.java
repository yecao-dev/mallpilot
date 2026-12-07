package com.mallpilot.core.model;

/** What a point on the floor graph is. Stores are nodes too, so routes end exactly at a store's door. */
public enum NodeType {
    STORE, ESCALATOR, ELEVATOR, ENTRANCE, CORRIDOR
}
