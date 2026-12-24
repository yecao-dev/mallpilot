package com.mallpilot.api.plan;

import com.mallpilot.core.solver.PlanMode;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/**
 * JSON body of POST /api/plan. Mirrors the solver input in the design doc (section 6), minus the queue
 * map: in LIVE mode the server looks up queue times itself, so clients cannot invent them.
 * Times are "HH:mm" (Jackson parses them into LocalTime).
 */
public record PlanRequest(String startNode, String endNode, LocalTime startTime, LocalTime deadline,
                          List<NeedDto> needs, List<List<String>> order, Set<String> completed,
                          PlanMode mode, boolean conservative) {

    public record NeedDto(String group, List<String> candidates, Integer dwellMin) {
    }
}
