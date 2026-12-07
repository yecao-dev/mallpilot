package com.mallpilot.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mallpilot.common.entity.MapEdgeEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MapEdgeMapper extends BaseMapper<MapEdgeEntity> {

    /** Map data is re-imported from CSV on every start, so we clear the table first. */
    @Delete("DELETE FROM map_edge")
    int deleteAll();
}
