package com.mallpilot.core.solver;

import com.mallpilot.core.graph.DistanceTable;
import com.mallpilot.core.graph.MallGraph;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.Store;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Picks one store per need and an order to visit them, so that you reach the exit as early as possible.
 *
 * <p>Brute force on purpose: at most 4 groups x 3 candidates gives 3^4 x 4! = 1,944 complete routes, which
 * takes about a millisecond. Exhaustive search is easy to test by hand and always finds the true best;
 * a heuristic would only be worth it with far more stops.
 *
 * <p>For each route we simulate the clock stop by stop: walk, wait for opening if early, queue, dwell, and
 * finally walk to the end node. The whole route is then judged:
 * <ol>
 *   <li>Routes where some stop cannot finish before that store closes are dropped.</li>
 *   <li>If nothing is left: {@link PlanStatus#INFEASIBLE_HOURS}.</li>
 *   <li>Otherwise the best route (earliest at the exit, then fewest floor changes) is OK or LATE.</li>
 * </ol>
 * Stateless and thread-safe: one instance serves every request.
 */
public final class RouteSolver {

    private final DistanceTable distances;
    private final MallGraph graph;
    private final Map<String, Store> stores;

    public RouteSolver(MallData data, DistanceTable distances) {
        this.distances = distances;
        this.graph = distances.graph();
        this.stores = data.stores().stream().collect(Collectors.toMap(Store::id, Function.identity()));
    }

    public Plan solve(TripRequest req) {
        List<Need> todo = remainingNeeds(req);
        Map<String, Set<String>> mustComeAfter = mustComeAfter(req, todo);

        Search search = new Search(req, todo, mustComeAfter);
        search.dfs(req.startNode(), toSec(req.startTime()));

        if (search.best == null) {
            return new Plan(PlanStatus.INFEASIBLE_HOURS, List.of(), List.of(), null, null, null, 0,
                    List.of("These stops cannot all be finished within opening hours, in any order."),
                    search.completeRoutes);
        }
        return search.best.toPlan(req, search.completeRoutes);
    }

    // ---------------------------------------------------------------- input checks

    private List<Need> remainingNeeds(TripRequest req) {
        requireNode(req.startNode());
        requireNode(req.endNode());
        Set<String> groups = new HashSet<>();
        List<Need> todo = new ArrayList<>();
        for (Need n : req.needs()) {
            if (!groups.add(n.group())) {
                throw new IllegalArgumentException("duplicate group " + n.group());
            }
            if (n.candidates().size() > TripRequest.MAX_CANDIDATES) {
                throw new IllegalArgumentException("group " + n.group() + " has more than "
                        + TripRequest.MAX_CANDIDATES + " candidates");
            }
            for (String id : n.candidates()) {
                if (!stores.containsKey(id)) {
                    throw new IllegalArgumentException("unknown store " + id);
                }
            }
            if (!req.completed().contains(n.group())) {
                todo.add(n);
            }
        }
        if (todo.size() > TripRequest.MAX_GROUPS) {
            throw new IllegalArgumentException("at most " + TripRequest.MAX_GROUPS + " groups");
        }
        return todo;
    }

    private void requireNode(String id) {
        if (!graph.contains(id)) {
            throw new IllegalArgumentException("unknown node " + id);
        }
    }

    /**
     * Turns order chains like ["headphones","food","clothing"] into "food must come after headphones",
     * "clothing must come after food". Constraints that mention a completed group are already satisfied.
     */
    private static Map<String, Set<String>> mustComeAfter(TripRequest req, List<Need> todo) {
        Set<String> all = req.needs().stream().map(Need::group).collect(Collectors.toSet());
        Set<String> open = todo.stream().map(Need::group).collect(Collectors.toSet());
        Map<String, Set<String>> after = new HashMap<>();
        for (List<String> chain : req.order()) {
            for (int i = 0; i + 1 < chain.size(); i++) {
                String before = chain.get(i);
                String later = chain.get(i + 1);
                if (!all.contains(before) || !all.contains(later)) {
                    throw new IllegalArgumentException("order mentions an unknown group: " + chain);
                }
                if (open.contains(before) && open.contains(later)) {
                    after.computeIfAbsent(later, k -> new HashSet<>()).add(before);
                }
            }
        }
        return after;
    }

    // ---------------------------------------------------------------- search

    /** A stop as simulated, in seconds since midnight. */
    private record Sim(Need need, Store store, int walkSec, int arrive, int waitOpen, int queueMin,
                       QueueSource source, Integer ageMin, int dwellMin, int leave) {
    }

    /** One complete route that fits every store's hours. */
    private final class Candidate {
        final List<Sim> stops;
        final int exitWalkSec;
        final int arriveExit;
        final int floorChanges;
        final String key; // store ids in visit order; last-resort tie-breaker so results are repeatable

        Candidate(TripRequest req, List<Sim> stops, int exitWalkSec, int arriveExit) {
            this.stops = List.copyOf(stops);
            this.exitWalkSec = exitWalkSec;
            this.arriveExit = arriveExit;
            this.floorChanges = countFloorChanges(req);
            this.key = stops.stream().map(s -> s.store().id()).collect(Collectors.joining(","));
        }

        private int countFloorChanges(TripRequest req) {
            List<String> full = new ArrayList<>();
            String at = req.startNode();
            for (Sim s : stops) {
                full.addAll(distances.path(at, s.store().nodeId()));
                at = s.store().nodeId();
            }
            full.addAll(distances.path(at, req.endNode()));
            int changes = 0;
            for (int i = 0; i + 1 < full.size(); i++) {
                if (graph.node(full.get(i)).floor() != graph.node(full.get(i + 1)).floor()) {
                    changes++;
                }
            }
            return changes;
        }

        Plan toPlan(TripRequest req, int tried) {
            List<PlannedStop> out = new ArrayList<>();
            List<String> assumptions = new ArrayList<>();
            String at = req.startNode();
            for (Sim s : stops) {
                String door = s.store().nodeId();
                out.add(new PlannedStop(s.need().group(), s.store().id(), s.walkSec(), toTime(s.arrive()),
                        ceilMin(s.waitOpen()), s.queueMin(), s.source(), s.ageMin(), s.dwellMin(),
                        toTime(s.leave()), distances.path(at, door)));
                if (s.source() == QueueSource.UNKNOWN && req.mode() == PlanMode.LIVE) {
                    assumptions.add(s.store().name() + ": no recent queue report, assumed "
                            + s.queueMin() + " min.");
                }
                at = door;
            }
            if (req.mode() == PlanMode.PLAN_AHEAD && !stops.isEmpty()) {
                assumptions.add("Planning ahead: queue times are not included"
                        + (req.conservative() ? " (assumed " + TripRequest.CONSERVATIVE_UNKNOWN_QUEUE_MIN
                        + " min per store)." : "."));
            }
            int deadline = toSec(req.deadline());
            boolean onTime = arriveExit <= deadline;
            return new Plan(onTime ? PlanStatus.OK : PlanStatus.LATE, out, distances.path(at, req.endNode()),
                    toTime(arriveExit),
                    onTime ? (deadline - arriveExit) / 60 : null,   // round spare time down
                    onTime ? null : ceilMin(arriveExit - deadline), // round lateness up
                    floorChanges, assumptions, tried);
        }
    }

    private static final Comparator<Candidate> BEST_FIRST = Comparator
            .comparingInt((Candidate c) -> c.arriveExit)
            .thenComparingInt(c -> c.floorChanges)
            .thenComparing(c -> c.key);

    /** Depth-first search over (which group next) x (which store for it), simulating the clock as it goes. */
    private final class Search {
        final TripRequest req;
        final List<Need> todo;
        final Map<String, Set<String>> mustComeAfter;
        final Set<String> placed = new HashSet<>();
        final List<Sim> route = new ArrayList<>();
        Candidate best;
        int completeRoutes;

        Search(TripRequest req, List<Need> todo, Map<String, Set<String>> mustComeAfter) {
            this.req = req;
            this.todo = todo;
            this.mustComeAfter = mustComeAfter;
        }

        void dfs(String at, int now) {
            if (route.size() == todo.size()) {
                finish(at, now);
                return;
            }
            for (Need need : todo) {
                if (placed.contains(need.group()) || !placed.containsAll(mustComeAfter.getOrDefault(need.group(), Set.of()))) {
                    continue; // already visited, or something that must come first has not been visited yet
                }
                placed.add(need.group());
                for (String storeId : need.candidates()) {
                    Sim sim = simulate(need, stores.get(storeId), at, now);
                    if (sim == null) {
                        continue; // unreachable, or cannot finish before closing: no route through here works
                    }
                    route.add(sim);
                    dfs(sim.store().nodeId(), sim.leave());
                    route.removeLast();
                }
                placed.remove(need.group());
            }
        }

        private void finish(String at, int now) {
            completeRoutes++;
            OptionalInt walk = distances.seconds(at, req.endNode());
            if (walk.isEmpty()) {
                return;
            }
            Candidate c = new Candidate(req, route, walk.getAsInt(), now + walk.getAsInt());
            if (best == null || BEST_FIRST.compare(c, best) < 0) {
                best = c;
            }
        }

        /** Walk there, wait for opening if early, queue, dwell. Null if it cannot be done within opening hours. */
        private Sim simulate(Need need, Store store, String from, int now) {
            OptionalInt walk = distances.seconds(from, store.nodeId());
            if (walk.isEmpty()) {
                return null;
            }
            int arrive = now + walk.getAsInt();
            int open = toSec(store.openTime());
            int start = Math.max(arrive, open);
            QueueEstimate q = req.mode() == PlanMode.LIVE ? req.queues().get(store.id()) : null;
            int queueMin = q != null ? q.minutes()
                    : req.conservative() ? TripRequest.CONSERVATIVE_UNKNOWN_QUEUE_MIN : 0;
            int dwell = need.dwellMin() != null ? need.dwellMin() : store.defaultDwellMin();
            int leave = start + (queueMin + dwell) * 60;
            if (leave > toSec(store.closeTime())) {
                return null;
            }
            return new Sim(need, store, walk.getAsInt(), arrive, start - arrive, queueMin,
                    q != null ? q.source() : QueueSource.UNKNOWN, q != null ? q.reportAgeMin() : null,
                    dwell, leave);
        }
    }

    // ---------------------------------------------------------------- time helpers

    private static int toSec(LocalTime t) {
        return t.toSecondOfDay();
    }

    private static LocalTime toTime(int sec) {
        return LocalTime.ofSecondOfDay(Math.min(sec, 24 * 3600 - 1));
    }

    private static int ceilMin(int sec) {
        return (sec + 59) / 60;
    }

    /** For callers (API, tests) that want store names. */
    public Map<String, Store> stores() {
        return new LinkedHashMap<>(stores);
    }
}
