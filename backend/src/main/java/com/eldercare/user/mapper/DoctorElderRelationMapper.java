package com.eldercare.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.user.entity.DoctorElderRelation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;

@Mapper
public interface DoctorElderRelationMapper extends BaseMapper<DoctorElderRelation> {
    @Insert("INSERT INTO relation_history (relation_type, account_id, elderly_id, created_by, created_at, unbound_by, unbound_at) "
            + "SELECT 'DOCTOR', doctor_id, elderly_id, created_by, created_at, #{actor}, #{now} FROM doctor_elder_relation "
            + "WHERE doctor_id = #{account} AND elderly_id = #{elder}")
    int archive(@Param("account") Long account, @Param("elder") Long elder,
                @Param("actor") Long actor, @Param("now") LocalDateTime now);
}
