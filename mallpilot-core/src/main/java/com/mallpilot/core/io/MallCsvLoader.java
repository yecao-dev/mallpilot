package com.mallpilot.core.io;

import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.MapEdge;
import com.mallpilot.core.model.MapNode;
import com.mallpilot.core.model.NodeType;
import com.mallpilot.core.model.Store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Reads nodes.csv, edges.csv and stores.csv from one mall folder and checks that they agree with each other.
 *
 * <p>Plain Java on purpose: no Spring, so it can be unit-tested in milliseconds and reused by any service.
 * The CSV format is simple (no quoted commas), so we split lines ourselves instead of adding a library.
 */
public final class MallCsvLoader {

    private MallCsvLoader() {
    }

    public static MallData load(Path dir) {
        List<MapNode> nodes = read(dir.resolve("nodes.csv"), 5, c -> new MapNode(
                c[0], Integer.parseInt(c[1]), Integer.parseInt(c[2]), Integer.parseInt(c[3]),
                NodeType.valueOf(c[4])));
        List<MapEdge> edges = read(dir.resolve("edges.csv"), 4, c -> new MapEdge(
                c[0], c[1], Integer.parseInt(c[2]), parseBool(c[3])));
        List<Store> stores = read(dir.resolve("stores.csv"), 8, c -> new Store(
                c[0], c[1], c[2], Integer.parseInt(c[3]), c[4],
                LocalTime.parse(c[5]), LocalTime.parse(c[6]), Integer.parseInt(c[7])));
        MallData data = new MallData(nodes, edges, stores);
        validate(data);
        return data;
    }

    /** Fail fast at startup instead of drawing a broken route later. */
    static void validate(MallData data) {
        Map<String, MapNode> byId = new HashMap<>();
        for (MapNode n : data.nodes()) {
            if (byId.put(n.id(), n) != null) {
                throw new MallDataException("duplicate node id " + n.id());
            }
        }
        Set<String> edgeKeys = new HashSet<>();
        for (MapEdge e : data.edges()) {
            if (!byId.containsKey(e.from()) || !byId.containsKey(e.to())) {
                throw new MallDataException("edge " + e.from() + "->" + e.to() + " points to an unknown node");
            }
            if (e.walkSeconds() <= 0) {
                throw new MallDataException("edge " + e.from() + "->" + e.to() + " must have walk_seconds > 0");
            }
            if (!edgeKeys.add(e.from() + "->" + e.to())) {
                throw new MallDataException("duplicate edge " + e.from() + "->" + e.to());
            }
        }
        Set<String> storeIds = new HashSet<>();
        for (Store s : data.stores()) {
            if (!storeIds.add(s.id())) {
                throw new MallDataException("duplicate store id " + s.id());
            }
            MapNode node = byId.get(s.nodeId());
            if (node == null || node.type() != NodeType.STORE) {
                throw new MallDataException("store " + s.id() + " must sit on a STORE node, got " + s.nodeId());
            }
            if (node.floor() != s.floor()) {
                throw new MallDataException("store " + s.id() + " floor " + s.floor()
                        + " does not match its node floor " + node.floor());
            }
            if (!s.openTime().isBefore(s.closeTime())) {
                throw new MallDataException("store " + s.id() + " opens after it closes");
            }
        }
    }

    private static <T> List<T> read(Path file, int columns, Function<String[], T> mapper) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new MallDataException("cannot read " + file.toAbsolutePath(), e);
        }
        List<T> rows = new ArrayList<>();
        // line 1 is the header
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] cols = line.split(",", -1);
            if (cols.length != columns) {
                throw new MallDataException(file.getFileName() + " line " + (i + 1)
                        + ": expected " + columns + " columns, got " + cols.length);
            }
            for (int c = 0; c < cols.length; c++) {
                cols[c] = cols[c].strip();
            }
            try {
                rows.add(mapper.apply(cols));
            } catch (RuntimeException e) {
                throw new MallDataException(file.getFileName() + " line " + (i + 1) + ": " + e.getMessage(), e);
            }
        }
        return List.copyOf(rows);
    }

    private static boolean parseBool(String s) {
        return switch (s.toLowerCase()) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("expected true/false, got " + s);
        };
    }
}
