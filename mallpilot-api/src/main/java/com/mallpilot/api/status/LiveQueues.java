package com.mallpilot.api.status;

import com.mallpilot.api.plan.QueueLookup;
import com.mallpilot.common.queue.QueueProperties;
import com.mallpilot.common.queue.QueueSummary;
import com.mallpilot.common.queue.QueueSummaryStore;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.Store;
import com.mallpilot.core.solver.QueueEstimate;
import com.mallpilot.core.solver.QueueSource;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the per-store summaries from Redis (one pipelined round trip) for both the status endpoint and
 * LIVE planning. Never touches MySQL: reads are the hot path, and Redis is where the worker puts the answer.
 */
@Component
public class LiveQueues implements QueueLookup {

    private final QueueSummaryStore store;
    private final List<String> storeIds;
    private final QueueProperties props;
    private final Clock clock;

    public LiveQueues(QueueSummaryStore store, MallData mall, QueueProperties props, Clock clock) {
        this.store = store;
        this.storeIds = mall.stores().stream().map(Store::id).toList();
        this.props = props;
        this.clock = clock;
    }

    @Override
    public Map<String, QueueEstimate> current() {
        Instant now = clock.instant();
        Map<String, QueueEstimate> out = new LinkedHashMap<>();
        for (QueueSummary s : store.readAll(storeIds)) {
            // Redis expires keys by its own clock; this check also covers an injected test clock.
            if (s.reportedAt().plus(props.ttl()).isAfter(now)) {
                out.put(s.storeId(), new QueueEstimate(s.waitMin(), s.demo() ? QueueSource.DEMO : QueueSource.REPORT,
                        (int) Duration.between(s.reportedAt(), now).toMinutes()));
            }
        }
        return out;
    }

    public List<String> storeIds() {
        return storeIds;
    }
}
