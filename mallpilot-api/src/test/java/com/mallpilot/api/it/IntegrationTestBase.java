package com.mallpilot.api.it;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;

/**
 * Real MySQL 8.4 and Redis 7.4 in throwaway Docker containers, shared by all integration tests.
 * {@code @ServiceConnection} points Spring's datasource and Redis settings at them automatically.
 *
 * <p>Containers start once per JVM (static block) and are reused by every test class, because Spring also
 * caches one application context for all of them; per-class containers would leave that context pointing
 * at a stopped database. Testcontainers' Ryuk sidecar removes them when the JVM exits.
 *
 * <p>The in-process worker is switched off so each test decides exactly when the outbox is processed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "mallpilot.data-dir=../data/test-mall",
        "mallpilot.worker.in-process=false",
})
public abstract class IntegrationTestBase {

    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    static {
        MYSQL.start();
        REDIS.start();
    }

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected StringRedisTemplate redis;

    @BeforeEach
    void cleanSlate() {
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM queue_report");
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
    }
}
