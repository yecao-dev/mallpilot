package com.mallpilot.api.plan;

import com.mallpilot.core.solver.QueueEstimate;

import java.util.Map;

/**
 * Where LIVE plans get current queue times from. Today: nothing (every queue is unknown).
 * The Redis-backed version arrives with queue reports in week 2.
 */
public interface QueueLookup {

    /** Latest valid estimate per store id; stores with no fresh report are simply absent. */
    Map<String, QueueEstimate> current();
}
