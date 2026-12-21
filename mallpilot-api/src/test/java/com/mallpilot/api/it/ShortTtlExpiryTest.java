package com.mallpilot.api.it;

import com.mallpilot.api.report.ReportRequest;
import com.mallpilot.api.report.ReportService;
import com.mallpilot.common.queue.OutboxProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Test 6b: a report expires by Redis's own clock (PEXPIREAT), with no cleanup job. Production keeps
 * 30 minutes; here the TTL is 3 s so the test can wait it out.
 */
@TestPropertySource(properties = "mallpilot.queue.ttl=3s")
class ShortTtlExpiryTest extends IntegrationTestBase {

    @Autowired
    ReportService reports;
    @Autowired
    OutboxProcessor worker;
    @Autowired
    MockMvc mvc;

    @Test
    void reportTurnsUnknownWhenItsRedisKeyExpires() throws Exception {
        reports.submit(new ReportRequest("S03", 20, UUID.randomUUID().toString(), UUID.randomUUID().toString()), false);
        worker.processBatch();
        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S03')].source").value("REPORT"));

        Thread.sleep(3_500);

        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S03')].source").value("UNKNOWN"));
        // The key is gone from Redis itself, not just filtered out by the app.
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(redis.hasKey("queue:latest:S03")));
    }
}
