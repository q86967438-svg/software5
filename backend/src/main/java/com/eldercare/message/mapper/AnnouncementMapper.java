package com.eldercare.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.message.entity.Announcement;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AnnouncementMapper extends BaseMapper<Announcement> {
    @Update("UPDATE announcement SET view_count = view_count + 1 WHERE id = #{id} AND status = 'PUBLISHED' AND deleted = 0")
    int incrementViewCount(@Param("id") Long id);

    @Update("UPDATE announcement SET status = 'PUBLISHED', publish_time = #{now}, updated_at = #{now} "
            + "WHERE id = #{id} AND status = 'DRAFT' AND deleted = 0")
    int publish(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE announcement SET deleted = 1, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int softDelete(@Param("id") Long id, @Param("now") LocalDateTime now);
}