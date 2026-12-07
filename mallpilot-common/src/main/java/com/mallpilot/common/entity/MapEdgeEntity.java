package com.mallpilot.common.entity;

import com.baomidou.mybatisplus.annotation.TableName;

/** Composite primary key (from_node, to_node), so no @TableId here. */
@TableName("map_edge")
public class MapEdgeEntity {
    private String fromNode;
    private String toNode;
    private Integer walkSeconds;
    private Boolean bidirectional;

    public MapEdgeEntity() {
    }

    public MapEdgeEntity(String fromNode, String toNode, Integer walkSeconds, Boolean bidirectional) {
        this.fromNode = fromNode;
        this.toNode = toNode;
        this.walkSeconds = walkSeconds;
        this.bidirectional = bidirectional;
    }

    public String getFromNode() { return fromNode; }
    public void setFromNode(String fromNode) { this.fromNode = fromNode; }
    public String getToNode() { return toNode; }
    public void setToNode(String toNode) { this.toNode = toNode; }
    public Integer getWalkSeconds() { return walkSeconds; }
    public void setWalkSeconds(Integer walkSeconds) { this.walkSeconds = walkSeconds; }
    public Boolean getBidirectional() { return bidirectional; }
    public void setBidirectional(Boolean bidirectional) { this.bidirectional = bidirectional; }
}
