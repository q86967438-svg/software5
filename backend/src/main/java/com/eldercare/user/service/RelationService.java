package com.eldercare.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.user.dto.UserDtos.DoctorElderVO;
import com.eldercare.user.dto.UserDtos.FamilyRelationVO;
import com.eldercare.user.dto.UserDtos.RelationBindRequest;
import com.eldercare.user.dto.UserDtos.RelationVO;
import com.eldercare.user.entity.DoctorElderRelation;
import com.eldercare.user.entity.FamilyElderRelation;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.DoctorElderRelationMapper;
import com.eldercare.user.mapper.FamilyElderRelationMapper;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.security.CurrentUser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelationService {
    private final DoctorElderRelationMapper doctorMapper;
    private final FamilyElderRelationMapper familyMapper;
    private final UserAccountMapper accountMapper;

    public RelationService(DoctorElderRelationMapper doctorMapper, FamilyElderRelationMapper familyMapper,
                           UserAccountMapper accountMapper) {
        this.doctorMapper = doctorMapper;
        this.familyMapper = familyMapper;
        this.accountMapper = accountMapper;
    }

    @Transactional
    public RelationVO bindDoctor(CurrentUser operator, RelationBindRequest request) {
        Long elderlyId = request == null ? null : request.resolvedElderId();
        Long doctorId = request == null ? null : request.doctorId();
        if (doctorId == null || elderlyId == null) {
            throw BizException.badRequest("医生和老人不能为空");
        }
        UserAccount doctor = requireRole(doctorId, Role.DOCTOR, "医生不存在");
        UserAccount elder = requireRole(elderlyId, Role.ELDER, "老人账号不存在");
        Long exists = doctorMapper.selectCount(new LambdaQueryWrapper<DoctorElderRelation>()
                .eq(DoctorElderRelation::getDoctorId, doctorId)
                .eq(DoctorElderRelation::getElderlyId, elderlyId));
        if (exists > 0) {
            throw BizException.conflict("该医患关系已绑定");
        }
        DoctorElderRelation relation = new DoctorElderRelation();
        relation.setDoctorId(doctorId);
        relation.setElderlyId(elderlyId);
        relation.setCreatedBy(operator.id());
        relation.setCreatedAt(TimeUtil.now());
        try {
            doctorMapper.insert(relation);
        } catch (DuplicateKeyException ex) {
            throw BizException.conflict("该医患关系已绑定");
        }
        return new RelationVO(relation.getId(), doctorId, doctor.getRealName(), elderlyId, elder.getRealName(),
                operator.id(), relation.getCreatedAt());
    }

    @Transactional
    public void unbindDoctor(CurrentUser operator, Long doctorId, Long elderlyId) {
        if (doctorId == null || elderlyId == null) {
            throw BizException.badRequest("医生和老人不能为空");
        }
        if (doctorMapper.archive(doctorId, elderlyId, operator.id(), TimeUtil.now()) != 1) {
            throw BizException.notFound("绑定关系不存在");
        }
        int deleted = doctorMapper.delete(new LambdaQueryWrapper<DoctorElderRelation>()
                .eq(DoctorElderRelation::getDoctorId, doctorId)
                .eq(DoctorElderRelation::getElderlyId, elderlyId));
        if (deleted == 0) {
            throw BizException.notFound("医患关系不存在");
        }
    }

    public PageResult<RelationVO> listDoctorRelations(Long doctorId, Long elderlyId, int page, int size) {
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<DoctorElderRelation> all = doctorMapper.selectList(new LambdaQueryWrapper<DoctorElderRelation>()
                .eq(doctorId != null, DoctorElderRelation::getDoctorId, doctorId)
                .eq(elderlyId != null, DoctorElderRelation::getElderlyId, elderlyId)
                .orderByDesc(DoctorElderRelation::getCreatedAt).orderByDesc(DoctorElderRelation::getId));
        List<RelationVO> items = new ArrayList<>();
        for (DoctorElderRelation r : PageResult.slice(all, p, s)) {
            UserAccount d = accountMapper.selectById(r.getDoctorId());
            UserAccount e = accountMapper.selectById(r.getElderlyId());
            items.add(new RelationVO(r.getId(), r.getDoctorId(), d == null ? null : d.getRealName(),
                    r.getElderlyId(), e == null ? null : e.getRealName(), r.getCreatedBy(), r.getCreatedAt()));
        }
        return new PageResult<>(items, all.size(), p, s);
    }

    @Transactional
    public FamilyRelationVO bindFamily(CurrentUser operator, RelationBindRequest request) {
        Long elderlyId = request == null ? null : request.resolvedElderId();
        Long familyId = request == null ? null : request.familyId();
        if (familyId == null || elderlyId == null) {
            throw BizException.badRequest("家属和老人不能为空");
        }
        UserAccount family = requireRole(familyId, Role.FAMILY, "家属账号不存在");
        UserAccount elder = requireRole(elderlyId, Role.ELDER, "老人账号不存在");
        Long exists = familyMapper.selectCount(new LambdaQueryWrapper<FamilyElderRelation>()
                .eq(FamilyElderRelation::getFamilyId, familyId)
                .eq(FamilyElderRelation::getElderlyId, elderlyId));
        if (exists > 0) {
            throw BizException.conflict("该亲属关系已绑定");
        }
        FamilyElderRelation relation = new FamilyElderRelation();
        relation.setFamilyId(familyId);
        relation.setElderlyId(elderlyId);
        relation.setCreatedBy(operator.id());
        relation.setCreatedAt(TimeUtil.now());
        try {
            familyMapper.insert(relation);
        } catch (DuplicateKeyException ex) {
            throw BizException.conflict("该亲属关系已绑定");
        }
        return new FamilyRelationVO(relation.getId(), familyId, family.getRealName(), elderlyId,
                elder.getRealName(), operator.id(), relation.getCreatedAt());
    }

    @Transactional
    public void unbindFamily(CurrentUser operator, Long familyId, Long elderlyId) {
        if (familyId == null || elderlyId == null) {
            throw BizException.badRequest("家属和老人不能为空");
        }
        if (familyMapper.archive(familyId, elderlyId, operator.id(), TimeUtil.now()) != 1) {
            throw BizException.notFound("绑定关系不存在");
        }
        int deleted = familyMapper.delete(new LambdaQueryWrapper<FamilyElderRelation>()
                .eq(FamilyElderRelation::getFamilyId, familyId)
                .eq(FamilyElderRelation::getElderlyId, elderlyId));
        if (deleted == 0) {
            throw BizException.notFound("亲属关系不存在");
        }
    }

    public PageResult<FamilyRelationVO> listFamilyRelations(Long familyId, Long elderlyId, int page, int size) {
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<FamilyElderRelation> all = familyMapper.selectList(new LambdaQueryWrapper<FamilyElderRelation>()
                .eq(familyId != null, FamilyElderRelation::getFamilyId, familyId)
                .eq(elderlyId != null, FamilyElderRelation::getElderlyId, elderlyId)
                .orderByDesc(FamilyElderRelation::getCreatedAt).orderByDesc(FamilyElderRelation::getId));
        List<FamilyRelationVO> items = new ArrayList<>();
        for (FamilyElderRelation r : PageResult.slice(all, p, s)) {
            UserAccount f = accountMapper.selectById(r.getFamilyId());
            UserAccount e = accountMapper.selectById(r.getElderlyId());
            items.add(new FamilyRelationVO(r.getId(), r.getFamilyId(), f == null ? null : f.getRealName(),
                    r.getElderlyId(), e == null ? null : e.getRealName(), r.getCreatedBy(), r.getCreatedAt()));
        }
        return new PageResult<>(items, all.size(), p, s);
    }

    public PageResult<DoctorElderVO> listEldersOfDoctor(Long doctorId, String keyword, int page, int size) {
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<DoctorElderRelation> relations = doctorMapper.selectList(new LambdaQueryWrapper<DoctorElderRelation>()
                .eq(DoctorElderRelation::getDoctorId, doctorId)
                .orderByDesc(DoctorElderRelation::getCreatedAt).orderByDesc(DoctorElderRelation::getId));
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<DoctorElderVO> all = new ArrayList<>();
        for (DoctorElderRelation r : relations) {
            UserAccount elder = accountMapper.selectById(r.getElderlyId());
            if (elder == null) {
                continue;
            }
            if (!kw.isEmpty() && !elder.getRealName().toLowerCase(Locale.ROOT).contains(kw)
                    && !elder.getUsername().toLowerCase(Locale.ROOT).contains(kw)) {
                continue;
            }
            all.add(new DoctorElderVO(elder.getId(), elder.getId(), elder.getUsername(), elder.getRealName(),
                    Validation.maskPhone(elder.getPhone()), r.getCreatedAt()));
        }
        all.sort(Comparator.comparing(DoctorElderVO::boundAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return new PageResult<>(PageResult.slice(all, p, s), all.size(), p, s);
    }

    private UserAccount requireRole(Long id, Role role, String missingMessage) {
        UserAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw BizException.notFound(missingMessage);
        }
        if (!role.name().equals(account.getRole())) {
            throw BizException.badRequest("账号角色不符合要求");
        }
        return account;
    }
}
