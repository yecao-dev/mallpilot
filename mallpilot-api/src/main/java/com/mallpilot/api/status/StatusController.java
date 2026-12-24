package com.mallpilot.api.status;

import com.mallpilot.core.solver.QueueEstimate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/** GET /api/mall/status: the latest line at every store. The frontend polls this every 5 seconds. */
@RestController
@RequestMapping("/api/mall")
public class StatusController {

    private final LiveQueues queues;
    private final Clock clock;

    public StatusController(LiveQueues queues, Clock clock) {
        this.queues = queues;
        this.clock = clock;
    }

    @GetMapping("/status")
    public MallStatusResponse status() {
        Map<String, QueueEstimate> live = queues.current();
        return new MallStatusResponse(Instant.now(clock).toString(), queues.storeIds().stream().map(id -> {
            QueueEstimate q = live.get(id);
            return q == null
                    ? new MallStatusResponse.StoreStatus(id, null, "UNKNOWN", null)
                    : new MallStatusResponse.StoreStatus(id, q.minutes(), q.source().name(), q.reportAgeMin());
        }).toList());
    }
}
