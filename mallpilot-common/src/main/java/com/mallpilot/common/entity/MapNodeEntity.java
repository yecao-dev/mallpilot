package com.mallpilot.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("map_node")
public class MapNodeEntity {
    @TableId(type = IdType.INPUT)
    private String id;
    private Integer floor;
    private Integer x;
    private Integer y;
    private String type;

    public MapNodeEntity() {
    }

    public MapNodeEntity(String id, Integer floor, Integer x, Integer y, String type) {
        this.id = id;
        this.floor = floor;
        this.x = x;
        this.y = y;
        this.type = type;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Integer getFloor() { return floor; }
    public void setFloor(Integer floor) { this.floor = floor; }
    public Integer getX() { return x; }
    public void setX(Integer x) { this.x = x; }
    public Integer getY() { return y; }
    public void setY(Integer y) { this.y = y; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
}
