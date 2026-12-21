package com.mallpilot.common.queue;

import java.time.Instant;

/** The Redis summary for one store: its latest valid report. */
public record QueueSummary(String storeId, int waitMin, Instant reportedAt, long reportId, boolean demo) {
}
