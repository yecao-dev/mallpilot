package com.mallpilot.common.queue;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Redis side of the queue summaries: key {@code queue:latest:{storeId}} is a hash holding that store's
 * latest valid report, and expires on its own 30 minutes after the report. No key = unknown.
 *
 * <p>Redis is a cache here, not the source of truth: if it is wiped, replaying the outbox (or one SQL query
 * for each store's latest report) rebuilds it.
 */
@Component
public class QueueSummaryStore {

    static final String PREFIX = "queue:latest:";

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<Long> updateLatest;

    public QueueSummaryStore(StringRedisTemplate redis) {
        this.redis = redis;
        this.updateLatest = new DefaultRedisScript<>();
        this.updateLatest.setLocation(new ClassPathResource("lua/update_latest.lua"));
        this.updateLatest.setResultType(Long.class);
    }

    /**
     * Compare-and-set in one atomic Lua call: write only if this report is newer than the stored one.
     *
     * @return true if Redis now holds this report, false if it already had a newer (or the same) one
     */
    public boolean writeIfNewer(QueueSummary s, Instant expireAt) {
        Long r = redis.execute(updateLatest, List.of(PREFIX + s.storeId()),
                String.valueOf(s.reportedAt().toEpochMilli()), String.valueOf(s.reportId()),
                String.valueOf(s.waitMin()), s.demo() ? "1" : "0", String.valueOf(expireAt.toEpochMilli()));
        return r != null && r == 1L;
    }

    /** Read many stores in one round trip (pipeline). Stores with no key are left out. */
    @SuppressWarnings("unchecked")
    public List<QueueSummary> readAll(Collection<String> storeIds) {
        List<String> ids = List.copyOf(storeIds);
        List<Object> raw = redis.executePipelined((RedisCallback<Object>) conn -> {
            StringRedisConnection c = (StringRedisConnection) conn;
            ids.forEach(id -> c.hGetAll(PREFIX + id));
            return null;
        });
        List<QueueSummary> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            parse(ids.get(i), (Map<String, String>) raw.get(i)).ifPresent(out::add);
        }
        return out;
    }

    public Optional<QueueSummary> read(String storeId) {
        return parse(storeId, redis.<String, String>opsForHash().entries(PREFIX + storeId));
    }

    private static Optional<QueueSummary> parse(String storeId, Map<String, String> h) {
        if (h == null || h.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new QueueSummary(storeId, Integer.parseInt(h.get("waitMin")),
                Instant.ofEpochMilli(Long.parseLong(h.get("reportedAt"))), Long.parseLong(h.get("reportId")),
                "1".equals(h.get("isDemo"))));
    }
}
