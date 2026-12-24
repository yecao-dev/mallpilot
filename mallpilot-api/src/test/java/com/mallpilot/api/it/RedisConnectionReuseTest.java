package com.mallpilot.api.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression test for a problem the k6 read test found: without a Lettuce pool, every pipelined read
 * opened its own TCP connection to Redis, and requests started failing at about 1,000 polling users.
 */
class RedisConnectionReuseTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Test
    void statusReadsReuseRedisConnections() throws Exception {
        mvc.perform(get("/api/mall/status")).andExpect(status().isOk());
        long before = connectionsEverOpened();

        for (int i = 0; i < 100; i++) {
            mvc.perform(get("/api/mall/status")).andExpect(status().isOk());
        }

        long opened = connectionsEverOpened() - before;
        assertTrue(opened < 20, "100 status reads opened " + opened + " new Redis connections");
    }

    private long connectionsEverOpened() {
        Properties stats = redis.execute((RedisCallback<Properties>) c -> c.serverCommands().info("stats"));
        return Long.parseLong(stats.getProperty("total_connections_received"));
    }
}
