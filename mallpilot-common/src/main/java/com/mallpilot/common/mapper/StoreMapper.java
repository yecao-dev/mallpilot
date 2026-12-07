package com.mallpilot.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mallpilot.common.entity.StoreEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface StoreMapper extends BaseMapper<StoreEntity> {

    /** Map data is re-imported from CSV on every start, so we clear the table first. */
    @Delete("DELETE FROM store")
    int deleteAll();
}
