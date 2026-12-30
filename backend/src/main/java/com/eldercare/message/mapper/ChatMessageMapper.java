package com.eldercare.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.message.entity.ChatMessage;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {
    @Update("<script>UPDATE chat_message SET read_status = 1, read_at = #{now} "
            + "WHERE session_id = #{sessionId} AND receiver_id = #{receiverId} AND read_status = 0 AND id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    int markSessionRead(@Param("sessionId") Long sessionId, @Param("receiverId") Long receiverId,
                        @Param("now") LocalDateTime now, @Param("ids") java.util.List<Long> ids);
}
