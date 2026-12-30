package com.eldercare.message.service;

import com.eldercare.user.dto.UserBrief;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface RelationQueryGateway {
    boolean canChat(Long userIdA, Long userIdB);

    List<Long> listContactIds(Long userId);

    boolean isReportReceiver(Long receiverId, Long elderlyId);

    Map<Long, UserBrief> findUserBriefs(Collection<Long> ids);

    UserBrief findUserBrief(Long id);
}