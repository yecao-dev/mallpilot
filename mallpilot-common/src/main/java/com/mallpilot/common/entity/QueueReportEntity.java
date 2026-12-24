package com.mallpilot.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/** One "the line here is about N minutes" report. reportedAt is server time in UTC. */
@TableName("queue_report")
public class QueueReportEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String storeId;
    private String reporterId;
    private String clientReqId;
    private Integer waitMin;
    private Boolean isDemo;
    private LocalDateTime reportedAt;

    public QueueReportEntity() {
    }

    public QueueReportEntity(String storeId, String reporterId, String clientReqId, int waitMin, boolean isDemo,
                             LocalDateTime reportedAt) {
        this.storeId = storeId;
        this.reporterId = reporterId;
        this.clientReqId = clientReqId;
        this.waitMin = waitMin;
        this.isDemo = isDemo;
        this.reportedAt = reportedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }
    public String getReporterId() { return reporterId; }
    public void setReporterId(String reporterId) { this.reporterId = reporterId; }
    public String getClientReqId() { return clientReqId; }
    public void setClientReqId(String clientReqId) { this.clientReqId = clientReqId; }
    public Integer getWaitMin() { return waitMin; }
    public void setWaitMin(Integer waitMin) { this.waitMin = waitMin; }
    public Boolean getIsDemo() { return isDemo; }
    public void setIsDemo(Boolean isDemo) { this.isDemo = isDemo; }
    public LocalDateTime getReportedAt() { return reportedAt; }
    public void setReportedAt(LocalDateTime reportedAt) { this.reportedAt = reportedAt; }
}
