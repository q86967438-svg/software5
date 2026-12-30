package com.eldercare.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.user.entity.FamilyElderRelation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;

@Mapper
public interface FamilyElderRelationMapper extends BaseMapper<FamilyElderRelation> {
    @Insert("INSERT INTO relation_history (relation_type, account_id, elderly_id, created_by, created_at, unbound_by, unbound_at) "
            + "SELECT 'FAMILY', family_id, elderly_id, created_by, created_at, #{actor}, #{now} FROM family_elder_relation "
            + "WHERE family_id = #{account} AND elderly_id = #{elder}")
    int archive(@Param("account") Long account, @Param("elder") Long elder,
                @Param("actor") Long actor, @Param("now") LocalDateTime now);
}
