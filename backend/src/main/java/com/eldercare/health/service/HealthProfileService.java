package com.eldercare.health.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.dto.HealthDtos.ProfileUpdateRequest;
import com.eldercare.health.dto.HealthDtos.ProfileVO;
import com.eldercare.health.entity.HealthProfile;
import com.eldercare.health.mapper.HealthProfileMapper;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import com.eldercare.user.service.Validation;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class HealthProfileService {
    private final HealthProfileMapper profileMapper;
    private final AccessService accessService;

    public HealthProfileService(HealthProfileMapper profileMapper, AccessService accessService) {
        this.profileMapper = profileMapper;
        this.accessService = accessService;
    }

    public boolean exists(Long elderlyId) {
        return elderlyId != null && profileMapper.selectById(elderlyId) != null;
    }

    public void ensureProfile(Long elderlyId) {
        if (profileMapper.selectById(elderlyId) != null) {
            return;
        }
        HealthProfile profile = new HealthProfile();
        profile.setElderlyId(elderlyId);
        profile.setVersion(0);
        profile.setCreatedAt(TimeUtil.now());
        profile.setUpdatedAt(TimeUtil.now());
        try {
            profileMapper.insert(profile);
        } catch (DuplicateKeyException ignored) {
            // 并发初始化时由数据库唯一键保证仅一行
        }
    }

    public ProfileVO get(CurrentUser user, Long elderlyId) {
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.READ);
        ensureProfile(elderlyId);
        return toVO(profileMapper.selectById(elderlyId), accessService.findUserBrief(elderlyId));
    }

    public ProfileVO update(CurrentUser user, Long elderlyId, ProfileUpdateRequest request) {
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        if (user == null || user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可维护健康档案");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
        ensureProfile(elderlyId);
        HealthProfile current = profileMapper.selectById(elderlyId);
        if (request == null) {
            throw BizException.badRequest("请填写档案内容");
        }
        if (request.version() != null && !request.version().equals(current.getVersion())) {
            throw BizException.conflict("档案已被修改，请刷新后重试");
        }
        String gender = request.gender();
        if (gender != null && !gender.isBlank() && !"MALE".equals(gender) && !"FEMALE".equals(gender)) {
            throw BizException.badRequest("性别不合法");
        }
        if (request.emergencyContactPhone() != null && !request.emergencyContactPhone().isBlank()) {
            Validation.requirePhone(request.emergencyContactPhone());
        }
        if (request.medicalHistory() != null && request.medicalHistory().length() > 1000) {
            throw BizException.badRequest("慢病史长度不能超过1000个字符");
        }
        if (request.allergy() != null && request.allergy().length() > 500) {
            throw BizException.badRequest("过敏史长度不能超过500个字符");
        }
        profileMapper.update(null, new LambdaUpdateWrapper<HealthProfile>()
                .eq(HealthProfile::getElderlyId, elderlyId)
                .set(HealthProfile::getGender, gender == null || gender.isBlank() ? null : gender)
                .set(HealthProfile::getBirthDate, request.birthDate())
                .set(HealthProfile::getMedicalHistory, request.medicalHistory())
                .set(HealthProfile::getAllergy, request.allergy())
                .set(HealthProfile::getEmergencyContactName, request.emergencyContactName())
                .set(HealthProfile::getEmergencyContactPhone, request.emergencyContactPhone())
                .set(HealthProfile::getUpdatedBy, user.id())
                .set(HealthProfile::getVersion, current.getVersion() + 1)
                .set(HealthProfile::getUpdatedAt, TimeUtil.now()));
        return toVO(profileMapper.selectById(elderlyId), accessService.findUserBrief(elderlyId));
    }

    public List<UserBrief> familyElders(CurrentUser user) {
        if (user == null || user.role() != Role.FAMILY) {
            throw BizException.forbidden("仅家属可查看绑定老人");
        }
        List<Long> ids = accessService.listElderlyIdsOfFamily(user.id());
        return ids.stream().map(accessService::findUserBrief).filter(java.util.Objects::nonNull).toList();
    }

    private ProfileVO toVO(HealthProfile p, UserBrief brief) {
        return new ProfileVO(p.getElderlyId(), brief == null ? null : brief.realName(), p.getGender(),
                p.getBirthDate(), p.getMedicalHistory(), p.getAllergy(), p.getEmergencyContactName(),
                p.getEmergencyContactPhone(), p.getUpdatedBy(),
                p.getVersion() == null ? 0 : p.getVersion(), p.getCreatedAt(), p.getUpdatedAt());
    }
}