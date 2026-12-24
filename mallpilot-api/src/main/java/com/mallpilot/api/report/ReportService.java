package com.mallpilot.api.report;

import com.mallpilot.common.entity.OutboxEventEntity;
import com.mallpilot.common.entity.QueueReportEntity;
import com.mallpilot.common.mapper.OutboxEventMapper;
import com.mallpilot.common.mapper.QueueReportMapper;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.Store;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stores a queue report and its outbox event in ONE transaction (transactional outbox).
 *
 * <p>Either both rows exist or neither does, so the worker can never miss a report that was stored, and
 * never chase one that was rolled back. Compare "write MySQL, then send a message": if the process dies
 * between the two, the message is lost.
 */
@Service
public class ReportService {

    public static final Set<Integer> ALLOWED_WAITS = Set.of(0, 10, 20, 30);

    private final QueueReportMapper reports;
    private final OutboxEventMapper outbox;
    private final Set<String> storeIds;
    private final Clock clock;

    public ReportService(QueueReportMapper reports, OutboxEventMapper outbox, MallData mall, Clock clock) {
        this.reports = reports;
        this.outbox = outbox;
        this.storeIds = mall.stores().stream().map(Store::id).collect(Collectors.toUnmodifiableSet());
        this.clock = clock;
    }

    public static void validate(ReportRequest r, Set<String> knownStores) {
        if (r.storeId() == null || !knownStores.contains(r.storeId())) {
            throw new IllegalArgumentException("unknown store " + r.storeId());
        }
        if (r.waitMin() == null || !ALLOWED_WAITS.contains(r.waitMin())) {
            throw new IllegalArgumentException("waitMin must be one of 0, 10, 20, 30");
        }
        requireId("reporterId", r.reporterId());
        requireId("clientReqId", r.clientReqId());
    }

    private static void requireId(String name, String v) {
        if (v == null || v.isBlank() || v.length() > 36) {
            throw new IllegalArgumentException(name + " must be 1-36 characters (a UUID)");
        }
    }

    @Transactional
    public ReportResponse submit(ReportRequest r, boolean demo) {
        validate(r, storeIds);

        QueueReportEntity existing = reports.findByRequest(r.reporterId(), r.clientReqId());
        if (existing != null) {
            return new ReportResponse(existing.getId(), "ACCEPTED", true); // retry: same answer, no new rows
        }
        LocalDateTime now = LocalDateTime.now(clock); // server time; the client's clock is never trusted
        QueueReportEntity row = new QueueReportEntity(r.storeId(), r.reporterId(), r.clientReqId(),
                r.waitMin(), demo, now);
        try {
            reports.insert(row);
        } catch (DuplicateKeyException race) {
            // Two copies of the same retry arrived at once; the unique key let exactly one in.
            QueueReportEntity winner = reports.findByRequest(r.reporterId(), r.clientReqId());
            return new ReportResponse(winner.getId(), "ACCEPTED", true);
        }
        outbox.insert(new OutboxEventEntity(r.storeId(), row.getId(), now));
        return new ReportResponse(row.getId(), "ACCEPTED", false);
    }

    public Set<String> storeIds() {
        return storeIds;
    }
}
