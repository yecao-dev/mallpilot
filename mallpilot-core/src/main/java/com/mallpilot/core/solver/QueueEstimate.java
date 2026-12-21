package com.mallpilot.core.solver;

/**
 * What we know about the line at one store right now.
 *
 * @param minutes      reported wait (0 / 10 / 20 / 30)
 * @param source       REPORT (a real person), DEMO (the demo console)
 * @param reportAgeMin how many minutes ago it was reported
 */
public record QueueEstimate(int minutes, QueueSource source, int reportAgeMin) {
}
