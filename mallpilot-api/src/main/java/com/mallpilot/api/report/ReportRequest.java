package com.mallpilot.api.report;

/**
 * @param reporterId  anonymous UUID the browser created once and keeps in localStorage
 * @param clientReqId new UUID per report; the browser reuses it when retrying the same report
 */
public record ReportRequest(String storeId, Integer waitMin, String reporterId, String clientReqId) {
}
