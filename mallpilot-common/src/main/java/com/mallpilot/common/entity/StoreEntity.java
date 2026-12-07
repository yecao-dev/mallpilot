package com.mallpilot.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalTime;

@TableName("store")
public class StoreEntity {
    @TableId(type = IdType.INPUT)
    private String id;
    private String name;
    private String category;
    private Integer floor;
    private String nodeId;
    private LocalTime openTime;
    private LocalTime closeTime;
    private Integer defaultDwellMin;

    public StoreEntity() {
    }

    public StoreEntity(String id, String name, String category, Integer floor, String nodeId,
                       LocalTime openTime, LocalTime closeTime, Integer defaultDwellMin) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.floor = floor;
        this.nodeId = nodeId;
        this.openTime = openTime;
        this.closeTime = closeTime;
        this.defaultDwellMin = defaultDwellMin;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getFloor() { return floor; }
    public void setFloor(Integer floor) { this.floor = floor; }
    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }
    public LocalTime getOpenTime() { return openTime; }
    public void setOpenTime(LocalTime openTime) { this.openTime = openTime; }
    public LocalTime getCloseTime() { return closeTime; }
    public void setCloseTime(LocalTime closeTime) { this.closeTime = closeTime; }
    public Integer getDefaultDwellMin() { return defaultDwellMin; }
    public void setDefaultDwellMin(Integer defaultDwellMin) { this.defaultDwellMin = defaultDwellMin; }
}
