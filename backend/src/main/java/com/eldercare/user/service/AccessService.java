package com.eldercare.user.service;

import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.security.CurrentUser;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface AccessService {
    void assertAccess(CurrentUser user, Long elderlyId, AccessOp op);

    boolean isDoctorOf(Long doctorId, Long elderlyId);

    boolean isFamilyOf(Long familyId, Long elderlyId);

    List<Long> listElderlyIdsOfDoctor(Long doctorId);

    List<Long> listElderlyIdsOfFamily(Long familyId);

    List<Long> listDoctorIdsOfElder(Long elderlyId);

    List<Long> listFamilyIdsOfElder(Long elderlyId);

    List<UserBrief> listReportCandidates(Long elderlyId);

    Map<Long, UserBrief> findUserBriefs(Collection<Long> ids);

    UserBrief findUserBrief(Long id);

    boolean userExists(Long id);

    boolean canChat(Long userIdA, Long userIdB);
}