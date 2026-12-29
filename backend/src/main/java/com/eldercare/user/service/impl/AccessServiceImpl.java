package com.eldercare.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.BizException;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.entity.DoctorElderRelation;
import com.eldercare.user.entity.FamilyElderRelation;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.AccountStatus;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.DoctorElderRelationMapper;
import com.eldercare.user.mapper.FamilyElderRelationMapper;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class AccessServiceImpl implements AccessService {
    private final UserAccountMapper accountMapper;
    private final DoctorElderRelationMapper doctorMapper;
    private final FamilyElderRelationMapper familyMapper;

    public AccessServiceImpl(UserAccountMapper accountMapper, DoctorElderRelationMapper doctorMapper,
                             FamilyElderRelationMapper familyMapper) {
        this.accountMapper = accountMapper;
        this.doctorMapper = doctorMapper;
        this.familyMapper = familyMapper;
    }

    @Override
    public void assertAccess(CurrentUser user, Long elderlyId, AccessOp op) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (elderlyId == null || user.role() == Role.ADMIN) {
            throw BizException.forbidden("无权访问该老人数据");
        }
        try {
            boolean allowed = switch (user.role()) {
                case ELDER -> user.id().equals(elderlyId) && op != AccessOp.MANAGE;
                case FAMILY -> op != AccessOp.MANAGE && isFamilyOf(user.id(), elderlyId);
                case DOCTOR -> isDoctorOf(user.id(), elderlyId);
                default -> false;
            };
            if (!allowed) {
                throw BizException.forbidden("无权访问该老人数据");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BizException.forbidden("无权访问该老人数据");
        }
    }

    @Override
    public boolean isDoctorOf(Long doctorId, Long elderlyId) {
        if (doctorId == null || elderlyId == null) {
            return false;
        }
        try {
            return doctorMapper.selectCount(new LambdaQueryWrapper<DoctorElderRelation>()
                    .eq(DoctorElderRelation::getDoctorId, doctorId)
                    .eq(DoctorElderRelation::getElderlyId, elderlyId)) > 0;
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public boolean isFamilyOf(Long familyId, Long elderlyId) {
        if (familyId == null || elderlyId == null) {
            return false;
        }
        try {
            return familyMapper.selectCount(new LambdaQueryWrapper<FamilyElderRelation>()
                    .eq(FamilyElderRelation::getFamilyId, familyId)
                    .eq(FamilyElderRelation::getElderlyId, elderlyId)) > 0;
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public List<Long> listElderlyIdsOfDoctor(Long doctorId) {
        if (doctorId == null) {
            return List.of();
        }
        return doctorMapper.selectList(new LambdaQueryWrapper<DoctorElderRelation>()
                        .eq(DoctorElderRelation::getDoctorId, doctorId)
                        .orderByAsc(DoctorElderRelation::getId))
                .stream().map(DoctorElderRelation::getElderlyId).toList();
    }

    @Override
    public List<Long> listElderlyIdsOfFamily(Long familyId) {
        if (familyId == null) {
            return List.of();
        }
        return familyMapper.selectList(new LambdaQueryWrapper<FamilyElderRelation>()
                        .eq(FamilyElderRelation::getFamilyId, familyId)
                        .orderByAsc(FamilyElderRelation::getId))
                .stream().map(FamilyElderRelation::getElderlyId).toList();
    }

    @Override
    public List<Long> listDoctorIdsOfElder(Long elderlyId) {
        if (elderlyId == null) {
            return List.of();
        }
        return doctorMapper.selectList(new LambdaQueryWrapper<DoctorElderRelation>()
                        .eq(DoctorElderRelation::getElderlyId, elderlyId)
                        .orderByAsc(DoctorElderRelation::getId))
                .stream().map(DoctorElderRelation::getDoctorId).toList();
    }

    @Override
    public List<Long> listFamilyIdsOfElder(Long elderlyId) {
        if (elderlyId == null) {
            return List.of();
        }
        return familyMapper.selectList(new LambdaQueryWrapper<FamilyElderRelation>()
                        .eq(FamilyElderRelation::getElderlyId, elderlyId)
                        .orderByAsc(FamilyElderRelation::getId))
                .stream().map(FamilyElderRelation::getFamilyId).toList();
    }

    @Override
    public List<UserBrief> listReportCandidates(Long elderlyId) {
        if (elderlyId == null) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        UserAccount elder = accountMapper.selectById(elderlyId);
        if (elder != null && Role.ELDER.name().equals(elder.getRole())) {
            ids.add(elderId(elder));
        }
        ids.addAll(listFamilyIdsOfElder(elderlyId));
        Map<Long, UserBrief> briefs = findUserBriefs(ids);
        return ids.stream().map(briefs::get).filter(Objects::nonNull).toList();
    }

    private Long elderId(UserAccount account) {
        return account.getId();
    }

    @Override
    public Map<Long, UserBrief> findUserBriefs(Collection<Long> ids) {
        Map<Long, UserBrief> result = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        List<Long> clean = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) {
            return result;
        }
        for (UserAccount account : accountMapper.selectBatchIds(clean)) {
            result.put(account.getId(), new UserBrief(account.getId(), account.getRealName(),
                    Role.valueOf(account.getRole())));
        }
        return result;
    }

    @Override
    public UserBrief findUserBrief(Long id) {
        if (id == null) {
            return null;
        }
        UserAccount account = accountMapper.selectById(id);
        if (account == null) {
            return null;
        }
        return new UserBrief(account.getId(), account.getRealName(), Role.valueOf(account.getRole()));
    }

    @Override
    public boolean userExists(Long id) {
        return id != null && accountMapper.selectById(id) != null;
    }

    @Override
    public boolean canChat(Long userIdA, Long userIdB) {
        if (userIdA == null || userIdB == null || userIdA.equals(userIdB)) {
            return false;
        }
        UserAccount a = accountMapper.selectById(userIdA);
        UserAccount b = accountMapper.selectById(userIdB);
        if (a == null || b == null || !AccountStatus.ENABLED.name().equals(a.getStatus())
                || !AccountStatus.ENABLED.name().equals(b.getStatus())) {
            return false;
        }
        Role ra = Role.valueOf(a.getRole());
        Role rb = Role.valueOf(b.getRole());
        if (ra == Role.DOCTOR || rb == Role.DOCTOR) {
            Long doctorId = ra == Role.DOCTOR ? userIdA : userIdB;
            Long peerId = ra == Role.DOCTOR ? userIdB : userIdA;
            Role peerRole = ra == Role.DOCTOR ? rb : ra;
            if (peerRole == Role.ELDER) {
                return isDoctorOf(doctorId, peerId);
            }
            if (peerRole == Role.FAMILY) {
                for (Long elderlyId : listElderlyIdsOfFamily(peerId)) {
                    if (isDoctorOf(doctorId, elderlyId)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}