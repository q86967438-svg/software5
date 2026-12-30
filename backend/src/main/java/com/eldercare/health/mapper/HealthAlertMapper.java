package com.eldercare.health.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.health.entity.HealthAlert;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface HealthAlertMapper extends BaseMapper<HealthAlert> {
    record PendingCount(Long elderlyId, long pending) {}

    @org.apache.ibatis.annotations.Select("<script>SELECT elderly_id AS elderlyId, COUNT(*) AS pending "
            + "FROM health_alert WHERE status IN ('PENDING','VIEWED') AND elderly_id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "GROUP BY elderly_id</script>")
    java.util.List<PendingCount> pendingByElder(@Param("ids") java.util.List<Long> ids);

    @Update("UPDATE health_alert SET status='VIEWED', viewed_at=#{now} WHERE id=#{id} AND status='PENDING'")
    int markViewed(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE health_alert SET status=#{status}, handle_note=#{note}, handled_by=#{doctorId}, handled_at=#{now} "
            + "WHERE id=#{id} AND status='VIEWED'")
    int handleTerminal(@Param("id") Long id, @Param("status") String status, @Param("note") String note,
                       @Param("doctorId") Long doctorId, @Param("now") LocalDateTime now);
}
