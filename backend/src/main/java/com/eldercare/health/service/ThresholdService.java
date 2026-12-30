package com.eldercare.health.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.api.HealthApi.ThresholdRule;
import com.eldercare.health.dto.HealthDtos.ThresholdItemRequest;
import com.eldercare.health.dto.HealthDtos.ThresholdSaveRequest;
import com.eldercare.health.dto.HealthDtos.ThresholdVO;
import com.eldercare.health.entity.HealthThreshold;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.enums.ThresholdComponent;
import com.eldercare.health.mapper.HealthThresholdMapper;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ThresholdService {
    private final HealthThresholdMapper thresholdMapper;
    private final AccessService accessService;

    public ThresholdService(HealthThresholdMapper thresholdMapper, AccessService accessService) {
        this.thresholdMapper = thresholdMapper;
        this.accessService = accessService;
    }

    public List<HealthThreshold> effectiveEntities(Long elderlyId, IndicatorType type) {
        List<HealthThreshold> rows = thresholdMapper.selectList(new LambdaQueryWrapper<HealthThreshold>()
                .eq(HealthThreshold::getIndicatorType, type.name())
                .in(HealthThreshold::getElderlyId, elderlyId, 0L));
        return selectRules(elderlyId, type, rows);
    }

    public Map<IndicatorType, List<ThresholdRule>> rulesFor(Long elderlyId, List<IndicatorType> types) {
        if (types.isEmpty()) return Map.of();
        List<HealthThreshold> rows = thresholdMapper.selectList(new LambdaQueryWrapper<HealthThreshold>()
                .in(HealthThreshold::getIndicatorType, types.stream().map(Enum::name).toList())
                .in(HealthThreshold::getElderlyId, elderlyId, 0L));
        Map<IndicatorType, List<ThresholdRule>> result = new LinkedHashMap<>();
        for (IndicatorType type : types) {
            result.put(type, selectRules(elderlyId, type, rows).stream()
                    .map(r -> new ThresholdRule(r.getComponent(), r.getLowerLimit(), r.getUpperLimit())).toList());
        }
        return result;
    }

    private List<HealthThreshold> selectRules(Long elderlyId, IndicatorType type, List<HealthThreshold> rows) {
        Map<String, HealthThreshold> chosen = new LinkedHashMap<>();
        for (HealthThreshold row : rows) {
            if (!type.name().equals(row.getIndicatorType())) continue;
            boolean personal = row.getElderlyId() != null && row.getElderlyId().equals(elderlyId);
            HealthThreshold existing = chosen.get(row.getComponent());
            if (existing == null || (personal && (existing.getElderlyId() == null || !existing.getElderlyId().equals(elderlyId)))) {
                chosen.put(row.getComponent(), row);
            }
        }
        List<HealthThreshold> result = new ArrayList<>();
        for (ThresholdComponent component : type.components()) {
            HealthThreshold row = chosen.get(component.name());
            if (row != null) {
                result.add(row);
            }
        }
        return result;
    }

    public List<ThresholdRule> rules(Long elderlyId, IndicatorType type) {
        return effectiveEntities(elderlyId, type).stream()
                .map(r -> new ThresholdRule(r.getComponent(), r.getLowerLimit(), r.getUpperLimit()))
                .toList();
    }

    public List<ThresholdVO> list(CurrentUser user, Long elderlyId) {
        requireDoctorForElder(user, elderlyId);
        return allEffectiveVO(elderlyId);
    }

    private List<ThresholdVO> allEffectiveVO(Long elderlyId) {
        List<ThresholdVO> result = new ArrayList<>();
        for (IndicatorType type : IndicatorType.values()) {
            List<HealthThreshold> rows = effectiveEntities(elderlyId, type);
            for (HealthThreshold row : rows) {
                result.add(new ThresholdVO(row.getId(), type.name(), row.getComponent(), row.getLowerLimit(),
                        row.getUpperLimit(), row.getElderlyId() != null && row.getElderlyId() == 0L,
                        row.getUpdatedBy(), row.getUpdatedAt()));
            }
        }
        return result;
    }

    @Transactional
    public List<ThresholdVO> save(CurrentUser user, Long elderlyId, String indicatorTypeRaw,
                                  ThresholdSaveRequest request) {
        requireDoctorForElder(user, elderlyId);
        IndicatorType type = IndicatorType.parse(indicatorTypeRaw);
        if (request == null || request.items() == null) {
            throw BizException.badRequest("请填写完整阈值");
        }
        List<ThresholdComponent> expected = type.components();
        if (request.items().size() != expected.size()) {
            throw BizException.badRequest("阈值分量必须完整覆盖该指标");
        }
        List<ThresholdItemRequest> validated = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ThresholdItemRequest item : request.items()) {
            if (item == null) {
                throw BizException.badRequest("阈值分量不能为空");
            }
            ThresholdComponent component = ThresholdComponent.parse(item.component());
            if (!expected.contains(component) || seen.contains(component.name())) {
                throw BizException.badRequest("阈值分量与指标不匹配");
            }
            seen.add(component.name());
            validateLimit(type, component, item.lowerLimit(), item.upperLimit());
            validated.add(item);
        }
        thresholdMapper.delete(new LambdaQueryWrapper<HealthThreshold>()
                .eq(HealthThreshold::getElderlyId, elderlyId)
                .eq(HealthThreshold::getIndicatorType, type.name()));
        for (ThresholdItemRequest item : validated) {
            HealthThreshold row = new HealthThreshold();
            row.setElderlyId(elderlyId);
            row.setIndicatorType(type.name());
            row.setComponent(item.component().trim().toUpperCase());
            row.setLowerLimit(item.lowerLimit());
            row.setUpperLimit(item.upperLimit());
            row.setUpdatedBy(user.id());
            row.setUpdatedAt(TimeUtil.now());
            thresholdMapper.insert(row);
        }
        return allEffectiveVO(elderlyId);
    }

    @Transactional
    public List<ThresholdVO> restoreDefault(CurrentUser user, Long elderlyId, String indicatorTypeRaw) {
        requireDoctorForElder(user, elderlyId);
        IndicatorType type = IndicatorType.parse(indicatorTypeRaw);
        thresholdMapper.delete(new LambdaQueryWrapper<HealthThreshold>()
                .eq(HealthThreshold::getElderlyId, elderlyId)
                .eq(HealthThreshold::getIndicatorType, type.name()));
        return allEffectiveVO(elderlyId);
    }

    private void validateLimit(IndicatorType type, ThresholdComponent component, BigDecimal lower, BigDecimal upper) {
        if (lower == null || upper == null) {
            throw BizException.badRequest("阈值上下限不能为空");
        }
        if (lower.compareTo(upper) >= 0) {
            throw BizException.badRequest("阈值下限必须小于上限");
        }
        BigDecimal min;
        BigDecimal max;
        int scale;
        if (type == IndicatorType.BLOOD_PRESSURE) {
            if (component == ThresholdComponent.SYSTOLIC) {
                min = new BigDecimal("60");
                max = new BigDecimal("260");
            } else {
                min = new BigDecimal("30");
                max = new BigDecimal("160");
            }
            scale = 0;
        } else {
            scale = type.scale();
            switch (type) {
                case BLOOD_GLUCOSE -> {
                    min = new BigDecimal("1.0");
                    max = new BigDecimal("35.0");
                }
                case HEART_RATE -> {
                    min = new BigDecimal("30");
                    max = new BigDecimal("220");
                }
                case WEIGHT -> {
                    min = new BigDecimal("2.0");
                    max = new BigDecimal("300.0");
                }
                case SPO2 -> {
                    min = new BigDecimal("50");
                    max = new BigDecimal("100");
                }
                default -> throw BizException.badRequest("不支持的指标类型");
            }
        }
        checkValue(lower, min, max, scale);
        checkValue(upper, min, max, scale);
    }

    private void checkValue(BigDecimal value, BigDecimal min, BigDecimal max, int scale) {
        if (value.stripTrailingZeros().scale() > scale) {
            throw BizException.badRequest(scale == 0 ? "该阈值必须为整数" : "该阈值最多保留1位小数");
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw BizException.badRequest("阈值超出合理范围");
        }
    }

    private void requireDoctorForElder(CurrentUser user, Long elderlyId) {
        if (user == null || user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可操作阈值");
        }
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
    }
}
