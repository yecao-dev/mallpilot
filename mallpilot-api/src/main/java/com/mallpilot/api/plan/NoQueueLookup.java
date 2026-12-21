package com.mallpilot.api.plan;

import com.mallpilot.core.solver.QueueEstimate;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Placeholder until queue reports exist (week 2): every queue is unknown. */
@Component
public class NoQueueLookup implements QueueLookup {

    @Override
    public Map<String, QueueEstimate> current() {
        return Map.of();
    }
}
