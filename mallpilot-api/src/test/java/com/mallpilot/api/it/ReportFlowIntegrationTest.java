package com.mallpilot.api.it;

import com.mallpilot.api.plan.QueueLookup;
import com.mallpilot.api.report.ReportRequest;
import com.mallpilot.api.report.ReportResponse;
import com.mallpilot.api.report.ReportService;
import com.mallpilot.api.report.ReportRateLimiter;
import com.mallpilot.api.report.TooManyRequestsException;
import com.mallpilot.common.queue.OutboxProcessor;
import com.mallpilot.core.solver.QueueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Report -> outbox -> worker -> Redis -> what LIVE planning sees, against real MySQL and Redis. */
class ReportFlowIntegrationTest extends IntegrationTestBase {

    @Autowired
    ReportService reports;
    @Autowired
    OutboxProcessor worker;
    @Autowired
    QueueLookup live;
    @Autowired
    ReportRateLimiter limiter;

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    @Test
    void reportAndOutboxEventAreWrittenTogether() {
        ReportResponse r = reports.submit(new ReportRequest("S02", 30, uuid(), uuid()), false);

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM queue_report", Integer.class));
        assertEquals(r.reportId(), jdbc.queryForObject("SELECT report_id FROM outbox_event", Long.class));
        assertEquals("NEW", jdbc.queryForObject("SELECT status FROM outbox_event", String.class));
    }

    /** Reliability test 1: retrying the same request three times stores one row and returns one id. */
    @Test
    void retriesAreIdempotent() {
        String reporter = uuid(), req = uuid();
        ReportResponse first = reports.submit(new ReportRequest("S02", 30, reporter, req), false);
        ReportResponse second = reports.submit(new ReportRequest("S02", 30, reporter, req), false);
        ReportResponse third = reports.submit(new ReportRequest("S02", 30, reporter, req), false);

        assertEquals(first.reportId(), second.reportId());
        assertEquals(first.reportId(), third.reportId());
        assertFalse(first.duplicate());
        assertTrue(second.duplicate() && third.duplicate());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM queue_report", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event", Integer.class));
    }

    @Test
    void workerPublishesTheLatestReportToRedis() {
        reports.submit(new ReportRequest("S02", 10, uuid(), uuid()), false);
        reports.submit(new ReportRequest("S02", 30, uuid(), uuid()), false);
        assertTrue(live.current().isEmpty(), "nothing is visible until the worker runs");

        assertEquals(2, worker.processBatch());

        var s02 = live.current().get("S02");
        assertEquals(30, s02.minutes());
        assertEquals(QueueSource.REPORT, s02.source());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE status='NEW'", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE status='DONE'", Integer.class));
    }

    @Test
    void redisKeyExpiresThirtyMinutesAfterTheReport() {
        reports.submit(new ReportRequest("S08", 20, uuid(), uuid()), false);
        worker.processBatch();

        long ttlMs = redis.getExpire("queue:latest:S08", java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue(ttlMs > 29 * 60_000 && ttlMs <= 30 * 60_000, "ttl was " + ttlMs);
    }

    @Test
    void processingTheSameEventsTwiceChangesNothing() {
        reports.submit(new ReportRequest("S02", 30, uuid(), uuid()), false);
        worker.processBatch();
        jdbc.update("UPDATE outbox_event SET status='NEW'"); // pretend the DONE commit was lost

        worker.processBatch();

        assertEquals(30, live.current().get("S02").minutes());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE status='DONE'", Integer.class));
    }

    @Test
    void demoReportsAreLabelledDemo() {
        reports.submit(new ReportRequest("S02", 30, "demo-console", uuid()), true);
        worker.processBatch();

        assertEquals(QueueSource.DEMO, live.current().get("S02").source());
    }

    @Test
    void eleventhReportInAMinuteIsRejected() {
        String reporter = uuid();
        for (int i = 0; i < 10; i++) {
            limiter.check(reporter);
        }
        assertThrows(TooManyRequestsException.class, () -> limiter.check(reporter));
        limiter.check(uuid()); // someone else is unaffected
    }
}
