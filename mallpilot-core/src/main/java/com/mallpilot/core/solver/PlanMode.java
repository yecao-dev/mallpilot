package com.mallpilot.core.solver;

/** Planning before leaving home vs. replanning while standing in the mall. */
public enum PlanMode {
    /** Ignore live reports (they will be stale by the time you arrive); every queue is UNKNOWN. */
    PLAN_AHEAD,
    /** Use the latest report from the last 30 minutes where there is one. */
    LIVE
}
