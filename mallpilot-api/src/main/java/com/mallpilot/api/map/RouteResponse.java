package com.mallpilot.api.map;

import java.util.List;

/** A fixed-order walk through several stops, one leg per consecutive pair. */
public record RouteResponse(List<Leg> legs, int totalSeconds) {

    public record Leg(String from, String to, int seconds, List<String> path) {
    }
}
