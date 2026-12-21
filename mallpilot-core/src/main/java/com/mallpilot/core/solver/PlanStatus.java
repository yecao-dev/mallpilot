package com.mallpilot.core.solver;

/**
 * Judged on the whole route, never store by store.
 */
public enum PlanStatus {
    /** You reach the exit by the deadline. */
    OK,
    /** Every stop fits inside its opening hours, but you reach the exit after the deadline. */
    LATE,
    /** No order of these stops can be finished inside opening hours, so a later deadline would not help. */
    INFEASIBLE_HOURS
}
