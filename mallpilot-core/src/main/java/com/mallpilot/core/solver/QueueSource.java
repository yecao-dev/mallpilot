package com.mallpilot.core.solver;

/** Where a queue time came from, so the UI can word it honestly. */
public enum QueueSource {
    /** Someone in the mall reported it within the last 30 minutes. */
    REPORT,
    /** Set from the demo console; shown as "demo", never passed off as a real report. */
    DEMO,
    /** Nobody reported anything; we assume 0 minutes (or 10 in conservative mode) and say so. */
    UNKNOWN
}
