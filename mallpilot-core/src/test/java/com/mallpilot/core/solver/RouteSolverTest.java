package com.mallpilot.core.solver;

import com.mallpilot.core.graph.DistanceTable;
import com.mallpilot.core.graph.MallGraph;
import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;
import com.mallpilot.core.model.Store;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every expected time here was worked out by hand from the walking-time table below (seconds, from
 * data/test-mall/edges.csv), then checked by the solver, not the other way round.
 *
 * <pre>
 *        EA   S01  S02  S03  S05  S06  S08
 *   EA    0    75  195  115  150  230  270
 *   S01  75     0  150   70  105  185  225
 *   S02 195   150    0  110  225  270  185
 *   S05 275   230  225  190    0  110  150
 *   S06 230   185  145  145  110    0   70
 *   S08 270   225  185  185  150   70    0
 * </pre>
 * EA = F1-ENTRANCE-A. Note S05 -> EA (275) is longer than EA -> S05 (150): the north escalator only goes up.
 */
class RouteSolverTest {

    private static final String EA = "F1-ENTRANCE-A";
    private static RouteSolver solver;

    @BeforeAll
    static void load() {
        MallData data = MallCsvLoader.load(Path.of("../data/test-mall"));
        solver = new RouteSolver(data, new DistanceTable(new MallGraph(data), data.nodes()));
    }

    // ------------------------------------------------------------------ helpers

    private static Need need(String group, Integer dwell, String... stores) {
        return new Need(group, List.of(stores), dwell);
    }

    private static LocalTime t(String hhmm) {
        return LocalTime.parse(hhmm);
    }

    private static TripRequest req(String start, String startTime, String deadline, List<Need> needs,
                                   List<List<String>> order) {
        return new TripRequest(start, EA, t(startTime), t(deadline), needs, order, Set.of(),
                PlanMode.PLAN_AHEAD, Map.of(), false);
    }

    private static TripRequest live(String start, String startTime, String deadline, List<Need> needs,
                                    List<List<String>> order, Set<String> completed,
                                    Map<String, QueueEstimate> queues) {
        return new TripRequest(start, EA, t(startTime), t(deadline), needs, order, completed,
                PlanMode.LIVE, queues, false);
    }

    private static final List<Need> DEMO_NEEDS = List.of(
            need("headphones", 20, "S01", "S06"),
            need("food", 35, "S02", "S08"));
    private static final List<List<String>> HEADPHONES_THEN_FOOD = List.of(List.of("headphones", "food"));
    private static final QueueEstimate LINE_30 = new QueueEstimate(30, QueueSource.REPORT, 2);

    // ------------------------------------------------------------------ hand-calculated table

    /**
     * name, request, expected status, expected store order, expected exit arrival, slack or late minutes.
     */
    static Stream<Arguments> handCalculated() {
        return Stream.of(
                Arguments.of("one stop: 75s + 20min + 75s",
                        req(EA, "10:00", "11:00", List.of(need("phone", 20, "S01")), List.of()),
                        PlanStatus.OK, List.of("S01"), "10:22:30", 37),

                Arguments.of("demo plan-ahead: Apple then Cheesecake, 420s walk + 55min",
                        req(EA, "14:00", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD),
                        PlanStatus.OK, List.of("S01", "S02"), "15:02", 8),

                Arguments.of("30-min line at Cheesecake: switch to Nordstrom Grill (570s + 55min), slack 5.5 -> 5",
                        live(EA, "14:00", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD, Set.of(), Map.of("S02", LINE_30)),
                        PlanStatus.OK, List.of("S01", "S08"), "15:04:30", 5),

                Arguments.of("replan from Apple at 14:20 with headphones done: 225 + 35min + 270",
                        live("S01", "14:20", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD, Set.of("headphones"),
                                Map.of("S02", LINE_30)),
                        PlanStatus.OK, List.of("S08"), "15:03:15", 6),

                Arguments.of("only Cheesecake allowed and it has a 30-min line: LATE by 22",
                        live(EA, "14:00", "15:10", List.of(need("headphones", 20, "S01"), need("food", 35, "S02")),
                                HEADPHONES_THEN_FOOD, Set.of(), Map.of("S02", LINE_30)),
                        PlanStatus.LATE, List.of("S01", "S02"), "15:32", 22),

                Arguments.of("order food -> phone forces the slower route (695s instead of 570s)",
                        req(EA, "14:00", "16:00", List.of(need("phone", 20, "S06"), need("food", 35, "S02")),
                                List.of(List.of("food", "phone"))),
                        PlanStatus.OK, List.of("S02", "S06"), "15:06:35", 53),

                Arguments.of("same two stops without an order: the faster direction wins",
                        req(EA, "14:00", "16:00", List.of(need("phone", 20, "S06"), need("food", 35, "S02")), List.of()),
                        PlanStatus.OK, List.of("S06", "S02"), "15:04:30", 55),

                Arguments.of("picks the closer of two clothing stores (Uniqlo 115s vs Zara 150s+275s back)",
                        req(EA, "14:00", "15:00", List.of(need("clothing", 20, "S03", "S05")), List.of()),
                        PlanStatus.OK, List.of("S03"), "14:23:50", 36),

                Arguments.of("walk to the exit counts: done at 14:39:30, but exit is 4.5 min away -> 2 min late",
                        req(EA, "14:00", "14:42", List.of(need("food", 35, "S08")), List.of()),
                        PlanStatus.LATE, List.of("S08"), "14:44", 2),

                Arguments.of("arrive before opening: wait until 10:00",
                        req(EA, "09:30", "11:00", List.of(need("phone", 20, "S01")), List.of()),
                        PlanStatus.OK, List.of("S01"), "10:21:15", 38),

                Arguments.of("finishes exactly at closing time is allowed (Verizon closes 20:00)",
                        req(EA, "19:41:10", "21:00", List.of(need("phone", 15, "S06")), List.of()),
                        PlanStatus.OK, List.of("S06"), "20:03:50", 56),

                Arguments.of("Nordstrom Grill would end 19:09:30 after its 19:00 close: use Cheesecake instead",
                        req(EA, "18:30", "20:00", List.of(need("food", 35, "S02", "S08")), List.of()),
                        PlanStatus.OK, List.of("S02"), "19:11:30", 48),

                Arguments.of("nothing left to do: just walk from Zara to the exit (275s, up escalator unusable)",
                        live("S05", "14:00", "15:00", DEMO_NEEDS, HEADPHONES_THEN_FOOD, Set.of("headphones", "food"), Map.of()),
                        PlanStatus.OK, List.of(), "14:04:35", 55),

                Arguments.of("three groups, chain order clothing -> phone -> food",
                        req(EA, "12:00", "14:00", List.of(need("clothing", 20, "S03"), need("phone", 15, "S04"),
                                need("food", 30, "S02")), List.of(List.of("clothing", "phone", "food"))),
                        // 115 + 70 + 70 + 195 = 450s = 7.5min, + 65min
                        PlanStatus.OK, List.of("S03", "S04", "S02"), "13:12:30", 47),

                Arguments.of("default dwell from stores.csv when the need has none (Apple 20)",
                        req(EA, "10:00", "11:00", List.of(need("phone", null, "S01")), List.of()),
                        PlanStatus.OK, List.of("S01"), "10:22:30", 37)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("handCalculated")
    void matchesHandCalculation(String name, TripRequest req, PlanStatus status, List<String> storeOrder,
                                String arriveExit, int slackOrLate) {
        Plan plan = solver.solve(req);

        assertEquals(status, plan.status());
        assertEquals(storeOrder, plan.stops().stream().map(PlannedStop::storeId).toList());
        assertEquals(t(arriveExit), plan.arriveExit());
        if (status == PlanStatus.OK) {
            assertEquals(slackOrLate, plan.slackMin());
            assertNull(plan.lateMin());
        } else {
            assertEquals(slackOrLate, plan.lateMin());
            assertNull(plan.slackMin());
        }
    }

    // ------------------------------------------------------------------ rules from the design doc, one test each

    @Test
    void infeasibleWhenTheOnlyRestaurantClosesBeforeYouCanFinish() {
        Plan plan = solver.solve(req(EA, "18:30", "23:00", List.of(need("food", 35, "S08")), List.of()));

        assertEquals(PlanStatus.INFEASIBLE_HOURS, plan.status());
        assertTrue(plan.stops().isEmpty());
        assertNull(plan.lateMin(), "a later deadline would not help, so do not show 'N min late'");
    }

    @Test
    void combinationConflictIsJudgedOnTheWholeRoute() {
        // Alone, Zara (done 19:47:30) and Verizon (done 19:33:50) both fit. Zara first means reaching
        // Verizon at 19:49:20 and finishing 20:04:20, after its 20:00 close.
        List<Need> needs = List.of(need("clothing", 30, "S05"), need("phone", 15, "S06"));
        List<List<String>> zaraFirst = List.of(List.of("clothing", "phone"));

        assertEquals(PlanStatus.OK, solver.solve(req(EA, "19:15", "23:00", needs.subList(0, 1), List.of())).status());
        assertEquals(PlanStatus.OK, solver.solve(req(EA, "19:15", "23:00", needs.subList(1, 2), List.of())).status());
        assertEquals(PlanStatus.INFEASIBLE_HOURS, solver.solve(req(EA, "19:15", "23:00", needs, zaraFirst)).status());
    }

    @Test
    void completedGroupsNeverReappear() {
        Plan plan = solver.solve(live("S01", "14:20", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD,
                Set.of("headphones"), Map.of()));

        assertTrue(plan.stops().stream().noneMatch(s -> s.group().equals("headphones")));
    }

    @Test
    void routeIsDrawnAlongCorridors() {
        Plan plan = solver.solve(req(EA, "14:00", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD));

        assertEquals(List.of(EA, "F1-C01", "F1-C02", "S01"), plan.stops().getFirst().path());
        assertEquals("S02", plan.exitPath().getFirst());
        assertEquals(EA, plan.exitPath().getLast());
    }

    @Test
    void neverWalksDownTheUpEscalator() {
        Plan plan = solver.solve(req("S05", "14:00", "15:00", List.of(need("phone", 15, "S01")), List.of()));

        List<String> path = plan.stops().getFirst().path();
        int down = path.indexOf("F2-ESC-N-UP");
        assertTrue(down < 0 || !path.get(down + 1).equals("F1-ESC-N-UP"), path.toString());
    }

    @Test
    void liveModeLabelsWhereEachQueueTimeCameFrom() {
        Plan plan = solver.solve(live(EA, "14:00", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD, Set.of(),
                Map.of("S08", new QueueEstimate(10, QueueSource.DEMO, 1))));

        PlannedStop apple = plan.stops().getFirst();
        assertEquals(QueueSource.UNKNOWN, apple.queueSource());
        assertTrue(plan.assumptions().stream().anyMatch(a -> a.startsWith("Apple: no recent queue report")));
    }

    @Test
    void planAheadIgnoresLiveReports() {
        TripRequest ahead = new TripRequest(EA, EA, t("14:00"), t("15:10"), DEMO_NEEDS, HEADPHONES_THEN_FOOD,
                Set.of(), PlanMode.PLAN_AHEAD, Map.of("S02", LINE_30), false);

        Plan plan = solver.solve(ahead);
        assertEquals(List.of("S01", "S02"), plan.stops().stream().map(PlannedStop::storeId).toList());
        assertEquals(0, plan.stops().get(1).queueMin());
    }

    @Test
    void conservativeModeAddsTenMinutesPerUnknownQueue() {
        TripRequest r = new TripRequest(EA, EA, t("10:00"), t("11:00"), List.of(need("phone", 20, "S01")),
                List.of(), Set.of(), PlanMode.PLAN_AHEAD, Map.of(), true);

        assertEquals(t("10:32:30"), solver.solve(r).arriveExit());
    }

    @Test
    void triesEveryStoreChoiceInEveryAllowedOrder() {
        // 2 x 2 stores, order fixed: 4 routes. Without the order: 2 orders x 4 = 8.
        assertEquals(4, solver.solve(req(EA, "14:00", "15:10", DEMO_NEEDS, HEADPHONES_THEN_FOOD)).candidatesTried());
        assertEquals(8, solver.solve(req(EA, "14:00", "15:10", DEMO_NEEDS, List.of())).candidatesTried());
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () ->
                solver.solve(req(EA, "14:00", "15:00", List.of(need("x", 10, "S99")), List.of())));
        assertThrows(IllegalArgumentException.class, () ->
                solver.solve(req(EA, "14:00", "15:00", List.of(need("x", 10, "S01")), List.of(List.of("x", "y")))));
        assertThrows(IllegalArgumentException.class, () ->
                solver.solve(req(EA, "14:00", "15:00", List.of(need("a", 5, "S01"), need("b", 5, "S02"),
                        need("c", 5, "S03"), need("d", 5, "S04"), need("e", 5, "S05")), List.of())));
    }

    @Test
    void tieOnTimeGoesToTheRouteWithFewerFloorChanges() {
        // Tiny mall: store S01 is upstairs, S02 is downstairs, both exactly 60s from the entrance.
        // By id S01 would win, so if S02 is chosen it is because of the floor-change rule.
        MallData tiny = new MallData(
                List.of(new MapNode("E", 1, 0, 0, NodeType.ENTRANCE),
                        new MapNode("L1", 1, 0, 0, NodeType.ELEVATOR),
                        new MapNode("L2", 2, 0, 0, NodeType.ELEVATOR),
                        new MapNode("S01", 2, 0, 0, NodeType.STORE),
                        new MapNode("S02", 1, 0, 0, NodeType.STORE)),
                List.of(new MapEdge("E", "L1", 20, true), new MapEdge("L1", "L2", 20, true),
                        new MapEdge("L2", "S01", 20, true), new MapEdge("E", "S02", 60, true)),
                List.of(new Store("S01", "Up", "food", 2, "S01", t("10:00"), t("21:00"), 30),
                        new Store("S02", "Down", "food", 1, "S02", t("10:00"), t("21:00"), 30)));
        RouteSolver small = new RouteSolver(tiny, new DistanceTable(new MallGraph(tiny), tiny.nodes()));

        Plan plan = small.solve(new TripRequest("E", "E", t("12:00"), t("13:00"),
                List.of(need("food", 30, "S01", "S02")), List.of(), Set.of(), PlanMode.PLAN_AHEAD, Map.of(), false));

        assertEquals("S02", plan.stops().getFirst().storeId());
        assertEquals(0, plan.floorChanges());
    }
}
