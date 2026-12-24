package com.mallpilot.api.it;

import com.mallpilot.common.queue.OutboxProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The HTTP contract of the week-2 endpoints, end to end. */
class ReportApiIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;
    @Autowired
    OutboxProcessor worker;

    private static String body(String store, int wait, String reporter) {
        return """
                {"storeId":"%s","waitMin":%d,"reporterId":"%s","clientReqId":"%s"}"""
                .formatted(store, wait, reporter, UUID.randomUUID());
    }

    @Test
    void reportIsAccepted202ThenVisibleInStatusAndLivePlan() throws Exception {
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON)
                        .content(body("S02", 30, UUID.randomUUID().toString())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S02')].source").value("UNKNOWN"));

        worker.processBatch();

        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S02')].waitMin").value(30))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S02')].source").value("REPORT"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S01')].source").value("UNKNOWN"));

        // The 60-second demo in one request: the 30-minute line moves dinner to Nordstrom Grill.
        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content("""
                        {"startNode":"F1-ENTRANCE-A","startTime":"14:00","deadline":"15:10","mode":"LIVE",
                         "needs":[{"group":"headphones","candidates":["S01","S06"],"dwellMin":20},
                                  {"group":"food","candidates":["S02","S08"],"dwellMin":35}],
                         "order":[["headphones","food"]]}"""))
                .andExpect(jsonPath("$.stops[1].storeId").value("S08"))
                .andExpect(jsonPath("$.slackMin").value(5));
    }

    @Test
    void badWaitIs400() throws Exception {
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON)
                        .content(body("S02", 25, UUID.randomUUID().toString())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownStoreIs400() throws Exception {
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON)
                        .content(body("S99", 10, UUID.randomUUID().toString())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooManyReportsIs429() throws Exception {
        String reporter = UUID.randomUUID().toString();
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(body("S02", 10, reporter)))
                    .andExpect(status().isAccepted());
        }
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(body("S02", 10, reporter)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void demoConsoleGoesThroughTheSamePipeline() throws Exception {
        mvc.perform(post("/api/demo/queue").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":\"S08\",\"waitMin\":20}"))
                .andExpect(status().isAccepted());
        worker.processBatch();
        mvc.perform(get("/api/mall/status"))
                .andExpect(jsonPath("$.stores[?(@.storeId=='S08')].source").value("DEMO"));
    }
}
