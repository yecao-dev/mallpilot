package com.mallpilot.api.report;

import com.mallpilot.common.queue.QueueProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/**
 * Fixed-window limit: at most N reports per reporter per clock minute.
 * Key {@code rl:report:{reporterId}:{epochMinute}}; INCR counts, the first hit sets a 60 s expiry.
 *
 * <p>Fixed windows allow a burst of 2N across a minute boundary. Fine for "stop a stuck button from
 * spamming"; a sliding window (sorted set or token bucket) would be the upgrade if abuse were real.
 */
@Component
public class ReportRateLimiter {

    private final StringRedisTemplate redis;
    private final QueueProperties props;
    private final Clock clock;
    private final int demoWritesPerMinute;

    public ReportRateLimiter(StringRedisTemplate redis, QueueProperties props, Clock clock,
                             @Value("${mallpilot.queue.demo-writes-per-minute:30}") int demoWritesPerMinute) {
        this.redis = redis;
        this.props = props;
        this.clock = clock;
        this.demoWritesPerMinute = demoWritesPerMinute;
    }

    public void check(String reporterId) {
        count("rl:report:" + reporterId, props.reportsPerMinute(), "reports");
    }

    /** The demo endpoint has no reporter, so the whole site shares one limit. Keeps a script from filling the database. */
    public void checkDemo() {
        count("rl:demo", demoWritesPerMinute, "demo changes");
    }

    private void count(String prefix, int limit, String what) {
        String key = prefix + ":" + clock.millis() / 60_000;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofSeconds(60));
        }
        if (count != null && count > limit) {
            throw new TooManyRequestsException("at most " + limit + " " + what + " per minute");
        }
    }
}
