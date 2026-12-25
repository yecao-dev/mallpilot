package com.mallpilot.api.plan;

import com.mallpilot.api.config.MallConfig;
import com.mallpilot.core.solver.QueueEstimate;
import com.mallpilot.core.solver.QueueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PlanController.class)
@Import(MallConfig.class)
@TestPropertySource(properties = "mallpilot.data-dir=../data/test-mall")
class PlanControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    QueueLookup queues;

    private static final String DEMO = """
            {"startNode":"F1-ENTRANCE-A","startTime":"14:00","deadline":"15:10",
             "needs":[{"group":"headphones","candidates":["S01","S06"],"dwellMin":20},
                      {"group":"food","candidates":["S02","S08"],"dwellMin":35}],
             "order":[["headphones","food"]], "mode":"%s"}
            """;

    @Test
    void plansTheDemoTrip() throws Exception {
        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content(DEMO.formatted("PLAN_AHEAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.stops[0].storeName").value("Apple"))
                .andExpect(jsonPath("$.stops[1].storeName").value("The Cheesecake Factory"))
                .andExpect(jsonPath("$.arriveExit").value("15:02"))
                .andExpect(jsonPath("$.slackMin").value(8));
    }

    @Test
    void liveModeUsesServerSideQueueTimes() throws Exception {
        when(queues.current()).thenReturn(Map.of("S02", new QueueEstimate(30, QueueSource.REPORT, 3)));

        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content(DEMO.formatted("LIVE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[1].storeId").value("S08"))
                .andExpect(jsonPath("$.slackMin").value(5));
    }

    @Test
    void unknownStoreIsA400WithAMessage() throws Exception {
        String body = """
                {"startNode":"F1-ENTRANCE-A","startTime":"14:00","deadline":"15:10",
                 "needs":[{"group":"x","candidates":["S99"]}]}""";
        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("S99")));
    }

    @Test
    void badTimeFormatIsA400() throws Exception {
        String body = """
                {"startNode":"F1-ENTRANCE-A","startTime":"2pm","deadline":"15:10","needs":[]}""";
        mvc.perform(post("/api/plan").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }
}
