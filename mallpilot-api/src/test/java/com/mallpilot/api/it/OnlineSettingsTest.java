package com.mallpilot.api.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Settings that only matter once the page (Vercel) and the api (Railway) are on different public domains. */
@TestPropertySource(properties = {
        "mallpilot.web.allowed-origins=https://page.example,https://other.example",
        "mallpilot.queue.demo-writes-per-minute=3",
})
class OnlineSettingsTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Test
    void onlyListedOriginsMayCallTheApi() throws Exception {
        mvc.perform(get("/api/mall/status").header("Origin", "https://page.example"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://page.example"));
        mvc.perform(get("/api/mall/status").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void preflightForJsonPostIsAllowed() throws Exception {
        mvc.perform(options("/api/reports").header("Origin", "https://page.example")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Headers", "content-type"));
    }

    @Test
    void demoWritesShareOneLimitAndThePageCanReadTheError() throws Exception {
        // Up to 3 per clock minute: 7 calls exceed that even if the minute rolls over halfway.
        int rejected = 0;
        for (int i = 0; i < 7; i++) {
            var res = mvc.perform(post("/api/demo/queue").header("Origin", "https://page.example")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"storeId\":\"S02\",\"waitMin\":30}")).andReturn().getResponse();
            if (res.getStatus() == 429) {
                rejected++;
                assertEquals("https://page.example",
                        res.getHeader("Access-Control-Allow-Origin"));
            }
        }
        assertTrue(rejected >= 1, "no demo write was rejected");
    }
}
