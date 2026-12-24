package com.mallpilot.api.it;

import com.mallpilot.api.report.ReportRequest;
import com.mallpilot.api.report.ReportService;
import com.mallpilot.common.queue.OutboxProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Test 6a: someone opens the December demo trip in January. The app's clock says January; opening hours
 * still come from the demo date (2026-12-12), while report time and freshness use the current time,
 * so a report submitted just now shows as "just now".
 *
 * <p>The injected Clock changes only what the app sees. Redis expiry runs on Redis's own clock, which
 * is why expiry is tested separately in ShortTtlExpiryTest.
 */
@Import(CrossDateClockTest.JanuaryClock.class)
class CrossDateClockTest extends IntegrationTestBase {

    static final Instant JANUARY = Instant.parse("2027-01-15T22:00:00Z");

    @TestConfiguration
    static class JanuaryClock {
        @Bean
        @Primary
        Clock januaryClock() {
            return Clock.fixed(JANUARY, ZoneOffset.UTC);
        }
    }

    @Autowired
    ReportService reports;
    @Autowired
    OutboxProcessor worker;
    @Autowired
    MockMvc mvc;

    @Test
    void reportMadeInJanuaryIsFreshAndPlanStillUsesDemoDateHours() throws Exception {
        reports.submit(new ReportRequest("S02", 30, UUID.randomUUID().toString(), UUID.randomUUID().toString()), false);
        assertEquals("2027-01-15 22:00",
                jdbc.queryForObject("SELECT DATE_FORMAT(reported_at, '%Y-%m-%d %H:%i') FROM queue_report", String.class),
                "stamped with server time, not the demo date");
        worker.processBatch();

        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.serverTime").value("2027-01-15T22:00:00Z"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S02')].source").value("REPORT"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S02')].ageMin").value(0));

        // Hours are those of 2026-12-12: Nordstrom Grill (closes 19:00) is still chosen for a 14:00 trip,
        // and the January report on Cheesecake is what pushes the plan there.
        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content("""
                        {"startNode":"F1-ENTRANCE-A","startTime":"14:00","deadline":"15:10","mode":"LIVE",
                         "needs":[{"group":"headphones","candidates":["S01","S06"],"dwellMin":20},
                                  {"group":"food","candidates":["S02","S08"],"dwellMin":35}],
                         "order":[["headphones","food"]]}"""))
                .andExpect(jsonPath("$.stops[1].storeId").value("S08"))
                .andExpect(jsonPath("$.slackMin").value(5));
    }
}
