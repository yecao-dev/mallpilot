package com.mallpilot.api.it;

import com.mallpilot.api.plan.QueueLookup;
import com.mallpilot.api.report.ReportRequest;
import com.mallpilot.api.report.ReportService;
import com.mallpilot.common.queue.OutboxProcessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reliability tests 2-5 from the design doc (test 1, retry idempotency, is in ReportFlowIntegrationTest;
 * test 6, cross-date, is in CrossDateClockTest and ShortTtlExpiryTest). Real MySQL and Redis.
 */
class ReliabilityTest extends IntegrationTestBase {

    @Autowired
    ReportService reports;
    @Autowired
    OutboxProcessor worker;
    @Autowired
    QueueLookup live;
    @Autowired
    MockMvc mvc;

    @AfterEach
    void removeHooks() {
        worker.setBeforeRedisWrite(null);
        worker.setAfterRedisWrite(null);
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    /** What MySQL says is the latest report for a store: the source of truth Redis must agree with. */
    private Map<String, Object> dbLatest(String store) {
        return jdbc.queryForMap("SELECT id, wait_min FROM queue_report WHERE store_id = ? "
                + "ORDER BY reported_at DESC, id DESC LIMIT 1", store);
    }

    private void drain() {
        while (worker.processBatch() > 0) {
            // keep going
        }
    }

    /**
     * Test 2: two reports for one store with the SAME timestamp. Every layer must pick the larger id,
     * not the larger wait and not whichever was processed last. The 30-min report is inserted first
     * (smaller id), so the expected winner is the later 10-min one.
     */
    @Test
    void sameTimestampTieGoesToTheLargerIdEverywhere() {
        jdbc.update("INSERT INTO queue_report (store_id, reporter_id, client_req_id, wait_min, reported_at) "
                + "VALUES ('S02', ?, ?, 30, UTC_TIMESTAMP(3))", uuid(), uuid());
        jdbc.update("INSERT INTO queue_report (store_id, reporter_id, client_req_id, wait_min, reported_at) "
                + "VALUES ('S02', ?, ?, 10, UTC_TIMESTAMP(3))", uuid(), uuid());
        jdbc.update("UPDATE queue_report SET reported_at = (SELECT t FROM (SELECT MIN(reported_at) t FROM queue_report) x)"); // exact tie
        List<Long> ids = jdbc.queryForList("SELECT id FROM queue_report ORDER BY id", Long.class);
        // One event per report, processed in reverse order to show arrival order does not matter.
        for (Long id : ids.reversed()) {
            jdbc.update("INSERT INTO outbox_event (store_id, report_id, created_at) VALUES ('S02', ?, NOW(3))", id);
            worker.processBatch();
        }

        long winner = ids.getLast();
        assertEquals(winner, ((Number) dbLatest("S02").get("id")).longValue());
        assertEquals(String.valueOf(winner), redis.opsForHash().get("queue:latest:S02", "reportId"));
        assertEquals(10, live.current().get("S02").minutes());
    }

    /**
     * Test 3: out-of-order write-back. Worker A reads the old value (10) and is paused before writing.
     * A newer report (30) arrives and worker B publishes it. When A resumes, the Lua compare-and-set must
     * refuse A's older value. (Merely processing in reverse order would not prove this: both workers would
     * re-read the database and both see 30.)
     */
    @Test
    void staleWriteFromASlowWorkerIsRejected() throws Exception {
        reports.submit(new ReportRequest("S08", 10, uuid(), uuid()), false);

        CountDownLatch aHasReadOldValue = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        worker.setBeforeRedisWrite(s -> {
            if (Thread.currentThread().getName().equals("worker-A")) {
                aHasReadOldValue.countDown();
                await(releaseA);
            }
        });

        CompletableFuture<Integer> a = new CompletableFuture<>();
        Thread ta = new Thread(() -> {
            try {
                a.complete(worker.processBatch());
            } catch (Throwable t) {
                a.completeExceptionally(t);
            }
        }, "worker-A");
        ta.start();
        assertTrue(aHasReadOldValue.await(10, TimeUnit.SECONDS), "worker A never reached the write");

        Thread.sleep(5); // make sure the next report gets a later millisecond
        reports.submit(new ReportRequest("S08", 30, uuid(), uuid()), false);
        // Worker B: SKIP LOCKED passes over A's locked event and takes only the new one.
        assertEquals(1, worker.processBatch());
        assertEquals("30", redis.opsForHash().get("queue:latest:S08", "waitMin"));

        releaseA.countDown();
        assertEquals(1, a.get(10, TimeUnit.SECONDS));

        assertEquals("30", redis.opsForHash().get("queue:latest:S08", "waitMin"), "A's older value must not win");
        assertEquals(30, live.current().get("S08").minutes());
        assertEquals(2, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'DONE'"));
    }

    /**
     * Test 4: backlog catch-up. Worker stopped, 500 requests arrive (50 are retries of earlier ones,
     * spread over many reporters so none is rate-limited). Then the worker starts. Success is not just
     * "no NEW left": every report must have exactly one DONE event and Redis must match MySQL.
     */
    @Test
    void backlogOf500RequestsCatchesUpExactly() throws Exception {
        String[] stores = {"S01", "S02", "S03", "S04", "S05", "S06", "S07", "S08"};
        int[] waits = {0, 10, 20, 30};
        record Sent(String store, int waitMin, String reporter, String req) {
        }
        List<Sent> sent = new ArrayList<>();
        for (int i = 0; i < 450; i++) {
            sent.add(new Sent(stores[i % stores.length], waits[(i / 8) % 4], "reporter-" + (i % 100), uuid()));
        }
        List<Sent> all = new ArrayList<>(sent);
        for (int i = 0; i < 50; i++) {
            all.add(sent.get(i * 9)); // retry with the same reporterId + clientReqId
        }
        // 450 + 50 = 500 requests; each of the 100 reporters sends 5 or fewer, under the 10/min limit.
        for (Sent s : all) {
            mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content("""
                            {"storeId":"%s","waitMin":%d,"reporterId":"%s","clientReqId":"%s"}"""
                            .formatted(s.store(), s.waitMin(), s.reporter(), s.req())))
                    .andExpect(status().isAccepted());
        }
        assertEquals(450, count("SELECT COUNT(*) FROM queue_report"));
        assertEquals(450, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'NEW'"));
        assertTrue(live.current().isEmpty(), "worker is off, nothing published yet");

        long t0 = System.nanoTime();
        drain();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf("backlog of 450 events drained in %d ms%n", ms);

        assertEquals(450, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'DONE'"));
        assertEquals(0, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'NEW'"));
        assertEquals(0, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'FAILED'"));
        var now = live.current();
        for (String store : stores) {
            Map<String, Object> db = dbLatest(store);
            assertEquals(String.valueOf(db.get("id")), redis.opsForHash().get("queue:latest:" + store, "reportId"), store);
            assertEquals(((Number) db.get("wait_min")).intValue(), now.get(store).minutes(), store);
        }
    }

    /**
     * Test 5: crash at the worst moment, after Redis is updated but before the events are marked DONE.
     * The batch transaction rolls back, so the events are still NEW; the next run processes them again.
     */
    @Test
    void crashBetweenRedisWriteAndDoneIsRepairedByTheNextRun() {
        long reportId = reports.submit(new ReportRequest("S05", 20, uuid(), uuid()), false).reportId();
        worker.setAfterRedisWrite(() -> {
            throw new IllegalStateException("simulated crash after Redis write");
        });

        assertThrows(IllegalStateException.class, worker::processBatch);
        assertEquals("20", redis.opsForHash().get("queue:latest:S05", "waitMin"), "Redis was written before the crash");
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'NEW'"), "DONE was rolled back");

        worker.setAfterRedisWrite(null); // "restart"
        assertEquals(1, worker.processBatch());

        assertEquals(1, count("SELECT COUNT(*) FROM queue_report"), "the report is stored exactly once");
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE status = 'DONE'"));
        assertEquals(0, count("SELECT COUNT(*) FROM outbox_event WHERE status <> 'DONE'"));
        assertEquals(String.valueOf(reportId), redis.opsForHash().get("queue:latest:S05", "reportId"));
        assertEquals(20, live.current().get("S05").minutes());
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("timed out waiting for the test to release the worker");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
