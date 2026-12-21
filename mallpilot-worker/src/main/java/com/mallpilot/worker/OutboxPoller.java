package com.mallpilot.worker;

import com.mallpilot.common.queue.OutboxProcessor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls the outbox every 200 ms and drains any backlog. */
@Component
public class OutboxPoller {

    private final OutboxProcessor processor;

    public OutboxPoller(OutboxProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${mallpilot.worker.poll-ms:200}")
    public void poll() {
        while (processor.processBatch() > 0) {
            // keep going until the backlog is empty
        }
    }
}
