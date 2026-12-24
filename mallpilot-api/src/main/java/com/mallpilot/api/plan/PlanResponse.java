package com.mallpilot.api.plan;

import com.mallpilot.core.model.Store;
import com.mallpilot.core.solver.Plan;
import com.mallpilot.core.solver.PlannedStop;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** The plan as the trip panel shows it. Times are "HH:mm" (seconds are dropped, the math keeps them). */
public record PlanResponse(String status, List<Stop> stops, List<String> exitPath, String arriveExit,
                           Integer slackMin, Integer lateMin, int floorChanges, List<String> assumptions,
                           int routesTried) {

    public record Stop(String group, String storeId, String storeName, double walkMin, String arrive,
                       int waitOpenMin, int queueMin, String queueSource, Integer reportAgeMin, int dwellMin,
                       String leave, List<String> path) {
    }

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    static PlanResponse from(Plan plan, Map<String, Store> stores) {
        return new PlanResponse(
                plan.status().name(),
                plan.stops().stream().map(s -> stop(s, stores.get(s.storeId()))).toList(),
                plan.exitPath(),
                fmt(plan.arriveExit()),
                plan.slackMin(),
                plan.lateMin(),
                plan.floorChanges(),
                plan.assumptions(),
                plan.candidatesTried());
    }

    private static Stop stop(PlannedStop s, Store store) {
        return new Stop(s.group(), s.storeId(), store.name(), Math.round(s.walkSec() / 6.0) / 10.0,
                fmt(s.arrive()), s.waitOpenMin(), s.queueMin(), s.queueSource().name(), s.reportAgeMin(),
                s.dwellMin(), fmt(s.leave()), s.path());
    }

    private static String fmt(LocalTime t) {
        return t == null ? null : t.format(HHMM);
    }
}
