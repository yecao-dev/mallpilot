package com.mallpilot.core.solver;

import java.time.LocalTime;
import java.util.List;

/**
 * One stop of the chosen route, with every time the trip panel shows.
 *
 * @param walkSec      walking seconds from the previous stop (or the start)
 * @param arrive       when you reach the door
 * @param waitOpenMin  minutes waiting for the store to open (0 if already open)
 * @param queueMin     minutes in line that we assumed
 * @param leave        when you walk out
 * @param path         node ids from the previous stop to this store, for drawing
 */
public record PlannedStop(String group, String storeId, int walkSec, LocalTime arrive, int waitOpenMin,
                          int queueMin, QueueSource queueSource, Integer reportAgeMin, int dwellMin,
                          LocalTime leave, List<String> path) {
}
