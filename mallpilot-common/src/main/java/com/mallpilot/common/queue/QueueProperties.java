package com.mallpilot.common.queue;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * mallpilot.queue.* settings.
 *
 * @param ttl         how long a report counts as "current" (30 min in production; tests shorten it)
 * @param batchSize   outbox events claimed per poll
 * @param maxAttempts failures before an event is parked as FAILED
 * @param reportsPerMinute rate limit per reporter
 */
@ConfigurationProperties("mallpilot.queue")
public record QueueProperties(Duration ttl, Integer batchSize, Integer maxAttempts, Integer reportsPerMinute) {

    public QueueProperties {
        ttl = ttl == null ? Duration.ofMinutes(30) : ttl;
        batchSize = batchSize == null ? 100 : batchSize;
        maxAttempts = maxAttempts == null ? 5 : maxAttempts;
        reportsPerMinute = reportsPerMinute == null ? 10 : reportsPerMinute;
    }
}
