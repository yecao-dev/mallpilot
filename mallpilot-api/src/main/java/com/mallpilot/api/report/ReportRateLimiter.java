package com.mallpilot.api.report;

import com.mallpilot.common.queue.QueueProperties;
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

    public ReportRateLimiter(StringRedisTemplate redis, QueueProperties props, Clock clock) {
        this.redis = redis;
        this.props = props;
        this.clock = clock;
    }

    public void check(String reporterId) {
        long minute = clock.millis() / 60_000;
        String key = "rl:report:" + reporterId + ":" + minute;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofSeconds(60));
        }
        if (count != null && count > props.reportsPerMinute()) {
            throw new TooManyRequestsException("at most " + props.reportsPerMinute() + " reports per minute");
        }
    }
}
