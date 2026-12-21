package com.mallpilot.common.queue;

import com.mallpilot.common.entity.OutboxEventEntity;
import com.mallpilot.common.entity.QueueReportEntity;
import com.mallpilot.common.mapper.OutboxEventMapper;
import com.mallpilot.common.mapper.QueueReportMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The worker's job, one batch at a time:
 * <ol>
 *   <li>Claim up to N NEW events with {@code FOR UPDATE SKIP LOCKED}.</li>
 *   <li>Group them by store. Five reports for one store need one refresh, not five.</li>
 *   <li>For each store, re-read the latest report <em>from MySQL</em> (not from the event), and if it is still
 *       fresh, write it to Redis with the compare-and-set Lua script.</li>
 *   <li>Mark the events DONE and commit.</li>
 * </ol>
 * At-least-once: a crash before commit means the batch is processed again. That is harmless because step 3
 * recomputes from the database instead of adding anything up, and the Lua script refuses older or equal data.
 *
 * <p>Lives in mallpilot-common so the same code runs inside the api (weeks 1-2) or in mallpilot-worker.
 */
@Component
public class OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);

    private final OutboxEventMapper events;
    private final QueueReportMapper reports;
    private final QueueSummaryStore summaries;
    private final QueueProperties props;
    private final Clock clock;

    /** Test hook: runs after Redis is written, before the events are marked DONE (crash test, week 3). */
    private volatile Runnable afterRedisWrite = () -> { };

    public OutboxProcessor(OutboxEventMapper events, QueueReportMapper reports, QueueSummaryStore summaries,
                           QueueProperties props, Clock clock) {
        this.events = events;
        this.reports = reports;
        this.summaries = summaries;
        this.props = props;
        this.clock = clock;
    }

    /** @return how many events this batch handled (0 = nothing to do) */
    @Transactional
    public int processBatch() {
        long started = System.nanoTime();
        List<OutboxEventEntity> batch = events.claimBatch(props.batchSize());
        if (batch.isEmpty()) {
            return 0;
        }
        Map<String, List<Long>> idsByStore = batch.stream().collect(Collectors.groupingBy(
                OutboxEventEntity::getStoreId, LinkedHashMap::new,
                Collectors.mapping(OutboxEventEntity::getId, Collectors.toList())));

        List<Long> done = new ArrayList<>();
        List<Long> failed = new ArrayList<>();
        for (Map.Entry<String, List<Long>> e : idsByStore.entrySet()) {
            try {
                refreshStore(e.getKey());
                done.addAll(e.getValue());
            } catch (RuntimeException ex) {
                log.warn("refresh of store {} failed, will retry: {}", e.getKey(), ex.toString());
                failed.addAll(e.getValue());
            }
        }
        afterRedisWrite.run();
        if (!done.isEmpty()) {
            events.markDone(done, LocalDateTime.now(clock));
        }
        if (!failed.isEmpty()) {
            events.recordFailure(failed, props.maxAttempts());
        }
        log.info("outbox batch: {} events, {} stores, {} failed, {} ms", batch.size(), idsByStore.size(),
                failed.size(), (System.nanoTime() - started) / 1_000_000);
        return batch.size();
    }

    private void refreshStore(String storeId) {
        QueueReportEntity latest = reports.latestForStore(storeId);
        if (latest == null) {
            return;
        }
        Instant reportedAt = latest.getReportedAt().toInstant(ZoneOffset.UTC);
        Instant expireAt = reportedAt.plus(props.ttl());
        if (!expireAt.isAfter(clock.instant())) {
            return; // older than 30 minutes: leave it "unknown"
        }
        summaries.writeIfNewer(new QueueSummary(storeId, latest.getWaitMin(), reportedAt, latest.getId(),
                Boolean.TRUE.equals(latest.getIsDemo())), expireAt);
    }

    public void setAfterRedisWrite(Runnable hook) {
        this.afterRedisWrite = hook == null ? () -> { } : hook;
    }
}
