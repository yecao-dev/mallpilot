package com.mallpilot.api.map;

import com.mallpilot.api.config.MallConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer only: no MySQL or Redis needed. */
@WebMvcTest(MapController.class)
@Import(MallConfig.class)
@TestPropertySource(properties = "mallpilot.data-dir=../data/test-mall")
class MapControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void mapListsNodesEdgesAndStoresWithHhMmHours() throws Exception {
        mvc.perform(get("/api/map"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes", hasSize(26)))
                .andExpect(jsonPath("$.stores", hasSize(8)))
                .andExpect(jsonPath("$.stores[0].open").value("10:00"));
    }

    @Test
    void routeReturnsTheCornerTurningPath() throws Exception {
        mvc.perform(get("/api/route").param("stops", "F1-ENTRANCE-A,S01,S05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs[0].path", contains("F1-ENTRANCE-A", "F1-C01", "F1-C02", "S01")))
                .andExpect(jsonPath("$.legs[1].seconds").value(105))
                .andExpect(jsonPath("$.totalSeconds").value(180));
    }

    @Test
    void unknownNodeIsABadRequest() throws Exception {
        mvc.perform(get("/api/route").param("stops", "F1-ENTRANCE-A,NOPE"))
                .andExpect(status().isBadRequest());
    }
}
