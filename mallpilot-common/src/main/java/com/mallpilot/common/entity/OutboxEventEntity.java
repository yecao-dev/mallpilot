package com.mallpilot.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/** "Store X has a new report, please refresh its summary." Written in the same transaction as the report. */
@TableName("outbox_event")
public class OutboxEventEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String storeId;
    private Long reportId;
    private String status;
    private Integer attempts;
    private LocalDateTime createdAt;
    private LocalDateTime processedAt;

    public OutboxEventEntity() {
    }

    public OutboxEventEntity(String storeId, Long reportId, LocalDateTime createdAt) {
        this.storeId = storeId;
        this.reportId = reportId;
        this.status = "NEW";
        this.attempts = 0;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }
    public Long getReportId() { return reportId; }
    public void setReportId(Long reportId) { this.reportId = reportId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getAttempts() { return attempts; }
    public void setAttempts(Integer attempts) { this.attempts = attempts; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getProcessedAt() { return processedAt; }
    public void setProcessedAt(LocalDateTime processedAt) { this.processedAt = processedAt; }
}
