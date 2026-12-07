package com.mallpilot.core.io;

import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;
import com.mallpilot.core.model.Store;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallCsvLoaderTest {

    // Maven runs tests with the module folder as working directory.
    private static final Path BELLEVUE = Path.of("../data/bellevue");

    @Test
    void loadsBellevueSquareSeedData() {
        MallData data = MallCsvLoader.load(BELLEVUE);

        assertTrue(data.stores().size() >= 6 && data.stores().size() <= 8, "MVP uses 6-8 stores");
        assertEquals(2, data.stores().stream().filter(s -> s.category().equals("food")).count(),
                "the replan demo needs two interchangeable restaurants");
        assertEquals(2, data.nodes().stream().mapToInt(MapNode::floor).distinct().count());
    }

    @Test
    void escalatorsAreOneWay() {
        MallData data = MallCsvLoader.load(BELLEVUE);

        List<MapEdge> crossFloor = data.edges().stream()
                .filter(e -> e.from().contains("ESC") && e.to().contains("ESC"))
                .toList();
        assertFalse(crossFloor.isEmpty());
        crossFloor.forEach(e -> assertFalse(e.bidirectional(), e.from() + " should be one-way"));
    }

    @Test
    void rejectsEdgeToUnknownNode() {
        MallData bad = new MallData(
                List.of(new MapNode("F1-C01", 1, 0, 0, NodeType.CORRIDOR)),
                List.of(new MapEdge("F1-C01", "F1-C99", 10, true)),
                List.of());
        assertThrows(MallDataException.class, () -> MallCsvLoader.validate(bad));
    }

    @Test
    void rejectsStoreOnWrongFloor() {
        MallData bad = new MallData(
                List.of(new MapNode("S01", 1, 0, 0, NodeType.STORE)),
                List.of(),
                List.of(new Store("S01", "Apple", "electronics", 2, "S01",
                        LocalTime.of(10, 0), LocalTime.of(21, 0), 20)));
        assertThrows(MallDataException.class, () -> MallCsvLoader.validate(bad));
    }
}
