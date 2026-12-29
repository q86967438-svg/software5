package com.eldercare.message.service;

import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.Role;
import com.eldercare.user.service.AccessService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class MessageRelationAdapter implements RelationQueryGateway {
    private final AccessService accessService;

    public MessageRelationAdapter(AccessService accessService) {
        this.accessService = accessService;
    }

    @Override
    public boolean canChat(Long userIdA, Long userIdB) {
        return accessService.canChat(userIdA, userIdB);
    }

    @Override
    public List<Long> listContactIds(Long userId) {
        UserBrief brief = accessService.findUserBrief(userId);
        if (brief == null || brief.role() == Role.ADMIN) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        if (brief.role() == Role.ELDER) {
            ids.addAll(accessService.listDoctorIdsOfElder(userId));
        } else if (brief.role() == Role.FAMILY) {
            for (Long elderlyId : accessService.listElderlyIdsOfFamily(userId)) {
                ids.addAll(accessService.listDoctorIdsOfElder(elderlyId));
            }
        } else if (brief.role() == Role.DOCTOR) {
            for (Long elderlyId : accessService.listElderlyIdsOfDoctor(userId)) {
                ids.add(elderlyId);
                ids.addAll(accessService.listFamilyIdsOfElder(elderlyId));
            }
        }
        ids.remove(userId);
        return new ArrayList<>(ids);
    }

    @Override
    public boolean isReportReceiver(Long receiverId, Long elderlyId) {
        return accessService.listReportCandidates(elderlyId).stream()
                .anyMatch(b -> b.id().equals(receiverId));
    }

    @Override
    public Map<Long, UserBrief> findUserBriefs(Collection<Long> ids) {
        return accessService.findUserBriefs(ids);
    }

    @Override
    public UserBrief findUserBrief(Long id) {
        return accessService.findUserBrief(id);
    }
}