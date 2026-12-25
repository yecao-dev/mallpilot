package com.mallpilot.api.report;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ReportController {

    /**
     * All demo-console writes share this reporter id, so they never use up a real user's rate limit;
     * they share one site-wide limit instead.
     */
    static final String DEMO_REPORTER = "demo-console";

    private final ReportService service;
    private final ReportRateLimiter limiter;

    public ReportController(ReportService service, ReportRateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    /**
     * 202 Accepted, not 200/201: the report is safely stored, but the summary other people see is updated
     * a moment later by the worker.
     */
    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReportResponse report(@RequestBody ReportRequest body) {
        ReportService.validate(body, service.storeIds()); // cheap 400 before touching Redis
        limiter.check(body.reporterId());
        return service.submit(body, false);
    }

    /** Demo console: same path as a real report (MySQL + outbox + worker), flagged is_demo so the UI says "demo". */
    @PostMapping("/demo/queue")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReportResponse demo(@RequestBody DemoQueueRequest body) {
        limiter.checkDemo();
        return service.submit(new ReportRequest(body.storeId(), body.waitMin(), DEMO_REPORTER,
                UUID.randomUUID().toString()), true);
    }

    public record DemoQueueRequest(String storeId, Integer waitMin) {
    }
}
