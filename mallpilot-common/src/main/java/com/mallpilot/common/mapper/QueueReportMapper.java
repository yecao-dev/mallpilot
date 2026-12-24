package com.mallpilot.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mallpilot.common.entity.QueueReportEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface QueueReportMapper extends BaseMapper<QueueReportEntity> {

    /** The row an earlier attempt of the same request wrote (unique key uk_reporter_req). */
    @Select("SELECT * FROM queue_report WHERE reporter_id = #{reporterId} AND client_req_id = #{clientReqId}")
    QueueReportEntity findByRequest(@Param("reporterId") String reporterId, @Param("clientReqId") String clientReqId);

    /**
     * Latest report for one store. "Latest" = later reported_at, ties broken by the larger id.
     * Served by idx_store_latest (store_id, reported_at, id), read backwards.
     */
    @Select("SELECT * FROM queue_report WHERE store_id = #{storeId} ORDER BY reported_at DESC, id DESC LIMIT 1")
    QueueReportEntity latestForStore(@Param("storeId") String storeId);
}
