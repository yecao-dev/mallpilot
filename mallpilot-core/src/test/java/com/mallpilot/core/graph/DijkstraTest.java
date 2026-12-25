package com.mallpilot.core.graph;

import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DijkstraTest {

    private static DistanceTable table;

    @BeforeAll
    static void loadBellevue() {
        MallData data = MallCsvLoader.load(Path.of("../data/test-mall"));
        table = new DistanceTable(new MallGraph(data), data.nodes());
    }

    /** Expected seconds worked out by hand from edges.csv. */
    @ParameterizedTest(name = "{0} -> {1} = {2}s")
    @CsvSource({
            "F1-ENTRANCE-A, S01, 75",    // 20 + 40 + 15
            "S01, S03, 70",              // S01-C02 15, C02-C03 40, C03-S03 15
            "S01, S05, 105",             // up the north escalator: 15+15+45+15+15
            "S05, S01, 230",             // north escalator is up-only, so take the elevator: 15+40+15+90+15+40+15
            "S08, F1-ENTRANCE-A, 270",   // south escalator down: 15+40+15+45+15+40+40+40+20
            "S02, S02, 0",
    })
    void walkingTimesMatchHandCalculation(String from, String to, int expectedSeconds) {
        assertEquals(expectedSeconds, table.seconds(from, to).orElseThrow());
    }

    @Test
    void pathFollowsCorridorsInsteadOfAStraightLine() {
        assertEquals(List.of("F1-ENTRANCE-A", "F1-C01", "F1-C02", "S01"), table.path("F1-ENTRANCE-A", "S01"));
    }

    @Test
    void goingDownNeverUsesTheUpEscalator() {
        List<String> path = table.path("S05", "S01");
        assertFalse(path.contains("F1-ESC-N-UP"), "would mean walking down an up escalator: " + path);
        assertTrue(path.contains("F2-ELEV") && path.contains("F1-ELEV"), path.toString());
    }

    @Test
    void pathStartsAtSourceAndEndsAtTarget() {
        List<String> path = table.path("S07", "S04");
        assertEquals("S07", path.getFirst());
        assertEquals("S04", path.getLast());
    }

    @Test
    void oneWayEscalatorAloneMakesTheReverseTripUnreachable() {
        // Two floors joined only by an up escalator: you can go up, never come back down.
        MallData tiny = new MallData(
                List.of(new MapNode("F1-ESC", 1, 0, 0, NodeType.ESCALATOR),
                        new MapNode("F2-ESC", 2, 0, 0, NodeType.ESCALATOR)),
                List.of(new MapEdge("F1-ESC", "F2-ESC", 45, false)),
                List.of());
        MallGraph g = new MallGraph(tiny);

        assertEquals(45, Dijkstra.run(g, "F1-ESC").secondsTo("F2-ESC").orElseThrow());
        assertTrue(Dijkstra.run(g, "F2-ESC").secondsTo("F1-ESC").isEmpty());
        assertEquals(List.of(), Dijkstra.run(g, "F2-ESC").pathTo("F1-ESC"));
    }

    @Test
    void picksTheShorterOfTwoRoutes() {
        // A -> B directly costs 100; A -> C -> B costs 30 + 30.
        MallData tri = new MallData(
                List.of(new MapNode("A", 1, 0, 0, NodeType.CORRIDOR),
                        new MapNode("B", 1, 0, 0, NodeType.CORRIDOR),
                        new MapNode("C", 1, 0, 0, NodeType.CORRIDOR)),
                List.of(new MapEdge("A", "B", 100, true),
                        new MapEdge("A", "C", 30, true),
                        new MapEdge("C", "B", 30, true)),
                List.of());
        ShortestPaths sp = Dijkstra.run(new MallGraph(tri), "A");
        assertEquals(60, sp.secondsTo("B").orElseThrow());
        assertEquals(List.of("A", "C", "B"), sp.pathTo("B"));
    }
}
