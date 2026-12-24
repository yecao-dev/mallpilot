package com.mallpilot.core.solver;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the solver needs. Stateless on purpose: to replan mid-trip, the client sends a new request
 * with {@code startNode} = where it is standing, {@code startTime} = now, and the finished groups in
 * {@code completed}. The server keeps no trip state.
 *
 * @param order        pairs [before, after] of group names, e.g. [["headphones","food"]]
 * @param completed    groups already done; they are skipped
 * @param queues       live queue estimates by store id (only used in LIVE mode); missing = unknown
 * @param conservative if true, assume 10 minutes for every store whose queue is unknown
 */
public record TripRequest(String startNode, String endNode, LocalTime startTime, LocalTime deadline,
                          List<Need> needs, List<List<String>> order, Set<String> completed,
                          PlanMode mode, Map<String, QueueEstimate> queues, boolean conservative) {

    public static final int MAX_GROUPS = 4;
    public static final int MAX_CANDIDATES = 3;
    public static final int CONSERVATIVE_UNKNOWN_QUEUE_MIN = 10;

    public TripRequest {
        needs = needs == null ? List.of() : List.copyOf(needs);
        order = order == null ? List.of() : order.stream().map(List::copyOf).toList();
        completed = completed == null ? Set.of() : Set.copyOf(completed);
        mode = mode == null ? PlanMode.PLAN_AHEAD : mode;
        queues = queues == null ? Map.of() : Map.copyOf(queues);
        if (startNode == null || endNode == null || startTime == null || deadline == null) {
            throw new IllegalArgumentException("startNode, endNode, startTime and deadline are required");
        }
    }
}
