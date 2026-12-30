package com.eldercare.analysis.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReportReadMapper {
    @Select("SELECT first_read_at FROM analysis_report_read WHERE report_id = #{reportId} AND reader_id = #{readerId}")
    LocalDateTime findFirstRead(@Param("reportId") Long reportId, @Param("readerId") Long readerId);

    @Insert("INSERT INTO analysis_report_read (report_id, reader_id, first_read_at) "
            + "VALUES (#{reportId}, #{readerId}, #{firstReadAt})")
    int insertRead(@Param("reportId") Long reportId, @Param("readerId") Long readerId,
                   @Param("firstReadAt") LocalDateTime firstReadAt);
}
