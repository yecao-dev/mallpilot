package com.mallpilot.api.report;

import com.mallpilot.common.queue.OutboxProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the outbox worker inside the api process. Switch it off with
 * {@code mallpilot.worker.in-process=false} when the standalone mallpilot-worker is running.
 */
@Component
@ConditionalOnProperty(name = "mallpilot.worker.in-process", havingValue = "true", matchIfMissing = true)
public class InProcessOutboxPoller {

    private final OutboxProcessor processor;

    public InProcessOutboxPoller(OutboxProcessor processor) {
        this.processor = processor;
    }

    /** fixedDelay (not fixedRate): the next poll starts 200 ms after the previous one finishes, so polls never overlap. */
    @Scheduled(fixedDelayString = "${mallpilot.worker.poll-ms:200}")
    public void poll() {
        // Drain the backlog, then rest until the next tick.
        while (processor.processBatch() > 0) {
            // keep going
        }
    }
}
