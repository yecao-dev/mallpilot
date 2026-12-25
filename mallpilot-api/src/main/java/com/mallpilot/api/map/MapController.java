package com.mallpilot.api.map;

import com.mallpilot.core.graph.DistanceTable;
import com.mallpilot.core.model.MallData;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api")
public class MapController {

    private final MapResponse map;
    private final DistanceTable distances;

    public MapController(MallData data, DistanceTable distances) {
        this.map = MapResponse.from(data); // built once; the map never changes while running
        this.distances = distances;
    }

    /** Floor graph + stores + hours. The frontend fetches this once and caches it. */
    @GetMapping("/map")
    public MapResponse map() {
        return map;
    }

    /**
     * Shortest walk through the given stops in the given order, e.g.
     * {@code /api/route?stops=F1-ENTRANCE-WEST,S01,S05,F1-ENTRANCE-WEST}. A debugging helper: the real planner
     * ({@code POST /api/plan}) also chooses stores and order.
     */
    @GetMapping("/route")
    public RouteResponse route(@RequestParam List<String> stops) {
        if (stops.size() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "need at least two stops");
        }
        List<RouteResponse.Leg> legs = new ArrayList<>();
        int total = 0;
        for (int i = 0; i + 1 < stops.size(); i++) {
            String from = stops.get(i);
            String to = stops.get(i + 1);
            if (!distances.graph().contains(from) || !distances.graph().contains(to)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown node in " + from + " -> " + to);
            }
            int seconds = distances.seconds(from, to).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "no walkable path " + from + " -> " + to));
            legs.add(new RouteResponse.Leg(from, to, seconds, distances.path(from, to)));
            total += seconds;
        }
        return new RouteResponse(legs, total);
    }
}
