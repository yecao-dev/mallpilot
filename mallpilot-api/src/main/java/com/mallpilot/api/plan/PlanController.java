package com.mallpilot.api.plan;

import com.mallpilot.core.solver.Need;
import com.mallpilot.core.solver.PlanMode;
import com.mallpilot.core.solver.RouteSolver;
import com.mallpilot.core.solver.TripRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * POST /api/plan: plan ahead, or replan mid-trip. Stateless: everything about the trip so far
 * (where you are, what is done) comes in the request.
 */
@RestController
@RequestMapping("/api")
public class PlanController {

    private final RouteSolver solver;
    private final QueueLookup queues;

    public PlanController(RouteSolver solver, QueueLookup queues) {
        this.solver = solver;
        this.queues = queues;
    }

    @PostMapping("/plan")
    public PlanResponse plan(@RequestBody PlanRequest body) {
        List<Need> needs = body.needs() == null ? List.of()
                : body.needs().stream().map(n -> new Need(n.group(), n.candidates(), n.dwellMin())).toList();
        PlanMode mode = body.mode() == null ? PlanMode.PLAN_AHEAD : body.mode();
        TripRequest req = new TripRequest(
                body.startNode(),
                body.endNode() == null ? body.startNode() : body.endNode(),
                body.startTime(), body.deadline(), needs, body.order(), body.completed(), mode,
                mode == PlanMode.LIVE ? queues.current() : Map.of(),
                body.conservative());
        return PlanResponse.from(solver.solve(req), solver.stores());
    }
}
