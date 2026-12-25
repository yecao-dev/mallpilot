package com.mallpilot.core.bellevue;

import com.mallpilot.core.graph.DistanceTable;
import com.mallpilot.core.graph.MallGraph;
import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;
import com.mallpilot.core.model.Store;
import com.mallpilot.core.solver.Need;
import com.mallpilot.core.solver.Plan;
import com.mallpilot.core.solver.PlanMode;
import com.mallpilot.core.solver.PlanStatus;
import com.mallpilot.core.solver.PlannedStop;
import com.mallpilot.core.solver.QueueEstimate;
import com.mallpilot.core.solver.QueueSource;
import com.mallpilot.core.solver.RouteSolver;
import com.mallpilot.core.solver.TripRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks on the map the app really shows (data/bellevue). The hand-calculated solver tests use the small
 * made-up mall in data/test-mall, so they stay valid when this map is corrected after a visit.
 */
class BellevueMapTest {

    private static final String WEST = "F1-ENTRANCE-WEST";
    private static final List<Need> DEMO_NEEDS = List.of(
            new Need("electronics", List.of("S01", "S06"), 20),
            new Need("food", List.of("S02", "S08"), 35));
    private static final List<List<String>> ELECTRONICS_THEN_FOOD = List.of(List.of("electronics", "food"));

    private static MallData data;
    private static DistanceTable distances;
    private static RouteSolver solver;

    @BeforeAll
    static void load() {
        data = MallCsvLoader.load(Path.of("../data/bellevue"));
        distances = new DistanceTable(new MallGraph(data), data.nodes());
        solver = new RouteSolver(data, distances);
    }

    /** Floors as listed on each store's page on bellevuecollection.com (read 2026-12-25). */
    @Test
    void storesAreOnTheFloorsTheMallLists() {
        Map<String, Integer> floors = data.stores().stream().collect(Collectors.toMap(Store::name, Store::floor));
        assertEquals(Map.of(
                "Apple", 2, "Uniqlo", 2, "Zara", 2, "Verizon", 2, "Nordstrom Grill", 2,
                "The Cheesecake Factory", 1, "LEGO Store", 1, "Sephora", 1, "Nordstrom Marketplace Cafe", 3), floors);
        assertTrue(data.stores().stream().filter(s -> s.category().equals("food")).count() >= 2,
                "the replan demo needs at least two interchangeable restaurants");
        assertEquals(Set.of(1, 2, 3), data.nodes().stream().map(MapNode::floor).collect(Collectors.toSet()));
    }

    @Test
    void everyStoreCanBeReachedFromEveryEntranceAndBack() {
        List<String> entrances = data.nodes().stream()
                .filter(n -> n.type() == NodeType.ENTRANCE).map(MapNode::id).toList();
        assertEquals(2, entrances.size());
        for (String entrance : entrances) {
            for (Store s : data.stores()) {
                assertTrue(distances.seconds(entrance, s.nodeId()).isPresent(), entrance + " -> " + s.name());
                assertTrue(distances.seconds(s.nodeId(), entrance).isPresent(), s.name() + " -> " + entrance);
            }
        }
    }

    @Test
    void landmarksAreLabelsOnly() {
        Set<String> landmarks = data.nodes().stream()
                .filter(n -> n.type() == NodeType.LANDMARK).map(MapNode::id).collect(Collectors.toSet());
        assertFalse(landmarks.isEmpty());
        for (MapEdge e : data.edges()) {
            assertFalse(landmarks.contains(e.from()) || landmarks.contains(e.to()), e.from() + " -> " + e.to());
        }
    }

    /** A bank is one escalator up and one down, so both directions exist, each as its own one-way edge. */
    @Test
    void escalatorBanksAreTwoOneWayEdges() {
        List<MapEdge> rides = data.edges().stream()
                .filter(e -> e.from().contains("-ESC-") && e.to().contains("-ESC-")).toList();
        assertEquals(12, rides.size());
        for (MapEdge e : rides) {
            assertFalse(e.bidirectional(), e.from() + " should be one-way");
            assertTrue(rides.stream().anyMatch(r -> r.from().equals(e.to()) && r.to().equals(e.from())),
                    "no escalator back from " + e.to());
        }
    }

    // ---- the three sample trips on the page (web/src/presets.ts) and the two-browser demo ----

    @Test
    void sampleTripVisitsAppleThenNordstromGrill() {
        Plan plan = solver.solve(trip(WEST, "14:00", "15:10", DEMO_NEEDS, ELECTRONICS_THEN_FOOD,
                Set.of(), PlanMode.PLAN_AHEAD, Map.of()));
        assertEquals(PlanStatus.OK, plan.status());
        assertEquals(List.of("S01", "S08"), storeIds(plan));
        assertEquals(5, plan.slackMin());
    }

    @Test
    void aLongLineAtNordstromGrillMovesDinnerToCheesecakeFactory() {
        // You are at Apple, done at 14:24, and someone just reported a 30-minute line at Nordstrom Grill.
        Plan plan = solver.solve(trip("S01", "14:24", "15:10", DEMO_NEEDS, ELECTRONICS_THEN_FOOD,
                Set.of("electronics"), PlanMode.LIVE, Map.of("S08", new QueueEstimate(30, QueueSource.REPORT, 1))));
        assertEquals(PlanStatus.OK, plan.status());
        assertEquals(List.of("S02"), storeIds(plan));
        assertTrue(plan.slackMin() >= 2, "still out before 15:10");
    }

    @Test
    void leavingBy1445IsLateButPossible() {
        Plan plan = solver.solve(trip(WEST, "14:00", "14:45", DEMO_NEEDS, ELECTRONICS_THEN_FOOD,
                Set.of(), PlanMode.PLAN_AHEAD, Map.of()));
        assertEquals(PlanStatus.LATE, plan.status());
    }

    @Test
    void zaraThenNordstromGrillLateInTheEveningCannotFitOpeningHours() {
        Need zara = new Need("clothing", List.of("S05"), 30);
        Need grill = new Need("food", List.of("S08"), 35);
        Plan both = solver.solve(trip(WEST, "19:15", "21:00", List.of(zara, grill),
                List.of(List.of("clothing", "food")), Set.of(), PlanMode.PLAN_AHEAD, Map.of()));
        assertEquals(PlanStatus.INFEASIBLE_HOURS, both.status());

        Plan grillAlone = solver.solve(trip(WEST, "19:15", "21:00", List.of(grill), List.of(),
                Set.of(), PlanMode.PLAN_AHEAD, Map.of()));
        assertEquals(PlanStatus.OK, grillAlone.status(), "the Grill alone still fits before it closes at 20:00");
    }

    private static TripRequest trip(String start, String startTime, String deadline, List<Need> needs,
                                    List<List<String>> order, Set<String> completed, PlanMode mode,
                                    Map<String, QueueEstimate> queues) {
        return new TripRequest(start, WEST, LocalTime.parse(startTime), LocalTime.parse(deadline), needs, order,
                completed, mode, queues, false);
    }

    private static List<String> storeIds(Plan plan) {
        return plan.stops().stream().map(PlannedStop::storeId).toList();
    }
}
