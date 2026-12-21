package com.mallpilot.api.report;

/** 202 body. {@code duplicate} is true when this was a retry of a report we already stored. */
public record ReportResponse(long reportId, String status, boolean duplicate) {
}
