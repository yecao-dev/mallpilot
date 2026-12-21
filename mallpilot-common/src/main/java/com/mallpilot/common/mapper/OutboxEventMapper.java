package com.mallpilot.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mallpilot.common.entity.OutboxEventEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OutboxEventMapper extends BaseMapper<OutboxEventEntity> {

    /**
     * Lock up to {@code limit} unprocessed events. SKIP LOCKED makes a second worker skip rows the first one
     * holds instead of waiting, so several workers can run side by side without taking the same event.
     * Must run inside a transaction: the locks last until commit.
     */
    @Select("SELECT * FROM outbox_event WHERE status = 'NEW' ORDER BY id LIMIT #{limit} FOR UPDATE SKIP LOCKED")
    List<OutboxEventEntity> claimBatch(@Param("limit") int limit);

    @Update("""
            <script>
            UPDATE outbox_event SET status = 'DONE', processed_at = #{now}
            WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>
            </script>""")
    int markDone(@Param("ids") List<Long> ids, @Param("now") LocalDateTime now);

    /**
     * Count one more failed try; after {@code maxAttempts} the event is parked as FAILED for a human to look at.
     * status is assigned before attempts on purpose: MySQL applies SET clauses left to right, so a later
     * clause would already see the incremented attempts.
     */
    @Update("""
            <script>
            UPDATE outbox_event SET status = IF(attempts + 1 >= #{maxAttempts}, 'FAILED', 'NEW'),
                   attempts = attempts + 1
            WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>
            </script>""")
    int recordFailure(@Param("ids") List<Long> ids, @Param("maxAttempts") int maxAttempts);

    @Select("SELECT COUNT(*) FROM outbox_event WHERE status = #{status}")
    long countByStatus(@Param("status") String status);
}
