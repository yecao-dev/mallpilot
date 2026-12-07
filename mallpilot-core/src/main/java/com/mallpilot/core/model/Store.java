package com.mallpilot.core.model;

import java.time.LocalTime;

/**
 * A store or restaurant.
 *
 * @param nodeId          the graph node at its entrance
 * @param openTime        opening time on the demo date (2026-12-12)
 * @param closeTime       closing time on the demo date; a visit must finish before this
 * @param defaultDwellMin how long a typical visit takes if the user does not say
 */
public record Store(String id, String name, String category, int floor, String nodeId,
                    LocalTime openTime, LocalTime closeTime, int defaultDwellMin) {
}
