package com.mallpilot.core.solver;

import java.time.LocalTime;
import java.util.List;

/**
 * The solver's answer.
 *
 * @param stops        empty for INFEASIBLE_HOURS
 * @param exitPath     node ids from the last stop to the end node
 * @param arriveExit   when you reach the end node; null for INFEASIBLE_HOURS
 * @param slackMin     minutes to spare at the exit (OK only)
 * @param lateMin      minutes past the deadline (LATE only)
 * @param floorChanges how many times the route changes floor (the tie-breaker)
 * @param assumptions  plain-language caveats, e.g. "Zara's line is unknown, assumed 0 min"
 */
public record Plan(PlanStatus status, List<PlannedStop> stops, List<String> exitPath, LocalTime arriveExit,
                   Integer slackMin, Integer lateMin, int floorChanges, List<String> assumptions,
                   int candidatesTried) {
}
