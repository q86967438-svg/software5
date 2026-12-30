package com.eldercare.health.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.api.HealthApi.AggDTO;
import com.eldercare.health.api.HealthApi.Granularity;
import com.eldercare.health.api.HealthApi.RecordDTO;
import com.eldercare.health.api.HealthApi.RecordFilter;
import com.eldercare.health.api.HealthApi.RecordQuery;
import com.eldercare.health.api.HealthApi.ThresholdRule;
import com.eldercare.health.dto.HealthDtos.DeviceReportRequest;
import com.eldercare.health.dto.HealthDtos.DeviceResultVO;
import com.eldercare.health.dto.HealthDtos.RecordSubmitRequest;
import com.eldercare.health.dto.HealthDtos.RecordVO;
import com.eldercare.health.entity.HealthAlert;
import com.eldercare.health.entity.HealthDevice;
import com.eldercare.health.entity.HealthRecord;
import com.eldercare.health.entity.HealthThreshold;
import com.eldercare.health.enums.AlertStatus;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.enums.RecordSource;
import com.eldercare.health.enums.ThresholdComponent;
import com.eldercare.health.mapper.HealthAlertMapper;
import com.eldercare.health.mapper.HealthDeviceMapper;
import com.eldercare.health.mapper.HealthRecordMapper;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.security.TokenService;
import com.eldercare.user.service.AccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import com.eldercare.user.dto.UserBrief;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealthRecordService implements HealthQueryService {
    private static final DateTimeFormatter SPACE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final HealthRecordMapper recordMapper;
    private final HealthAlertMapper alertMapper;
    private final HealthDeviceMapper deviceMapper;
    private final HealthProfileService profileService;
    private final ThresholdService thresholdService;
    private final AccessService accessService;

    public HealthRecordService(HealthRecordMapper recordMapper, HealthAlertMapper alertMapper,
                               HealthDeviceMapper deviceMapper, HealthProfileService profileService,
                               ThresholdService thresholdService, AccessService accessService) {
        this.recordMapper = recordMapper;
        this.alertMapper = alertMapper;
        this.deviceMapper = deviceMapper;
        this.profileService = profileService;
        this.thresholdService = thresholdService;
        this.accessService = accessService;
    }

    @Transactional
    public RecordVO submit(CurrentUser user, Long elderlyId, RecordSubmitRequest request) {
        if (user == null || user.role() == Role.ADMIN) {
            throw BizException.forbidden("无权录入该老人数据");
        }
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.REPORT);
        if (request == null) {
            throw BizException.badRequest("请填写健康记录");
        }
        IndicatorType type = IndicatorType.parse(request.indicatorType());
        LocalDateTime measuredAt = parseMeasuredAt(request.measuredAt());
        RecordSource source = switch (user.role()) {
            case ELDER -> RecordSource.SELF;
            case FAMILY -> RecordSource.FAMILY;
            case DOCTOR -> RecordSource.DOCTOR;
            default -> throw BizException.forbidden("无权录入该老人数据");
        };
        profileService.ensureProfile(elderlyId);
        HealthRecord record = buildAndInsertRecord(elderlyId, type, request.systolic(), request.diastolic(),
                request.valueNum(), measuredAt, source.name(), user.id(), null);
        HealthAlert alert = Boolean.TRUE.equals(record.getIsAbnormal()) ? findAlert(record.getId()) : null;
        return toVO(record, alert, new UserBrief(user.id(), user.realName(), user.role()));
    }

    @Transactional
    public DeviceResultVO ingestDevice(DeviceReportRequest request) {
        if (request == null || isBlank(request.deviceId()) || isBlank(request.deviceToken())) {
            throw BizException.badRequest("设备ID和凭证不能为空");
        }
        HealthDevice device = deviceMapper.selectOne(new LambdaQueryWrapper<HealthDevice>()
                // Lock before any consistent read. Duplicate uploads then see the first committed record.
                .eq(HealthDevice::getDeviceId, request.deviceId().trim()).last("FOR UPDATE"));
        if (device == null || !"ENABLED".equals(device.getStatus())
                || !TokenService.sha256(request.deviceToken()).equals(device.getTokenHash())) {
            throw BizException.unauthorized("设备凭证无效");
        }
        if (request.elderlyId() == null) {
            throw BizException.badRequest("老人ID不能为空");
        }
        if (!device.getElderlyId().equals(request.elderlyId())) {
            throw BizException.forbidden("设备未绑定该老人");
        }
        IndicatorType type = IndicatorType.parse(request.indicatorType());
        LocalDateTime measuredAt = parseMeasuredAt(request.measuredAt());
        validateValues(type, request.systolic(), request.diastolic(), request.valueNum());
        if (!accessService.userExists(device.getElderlyId())) {
            throw BizException.notFound("老人不存在");
        }
        HealthRecord existing = findDeviceDuplicate(device.getDeviceId(), type, measuredAt);
        if (existing != null) {
            return toDeviceResult(existing, true);
        }
        if (!profileService.exists(device.getElderlyId())) {
            throw BizException.notFound("健康档案不存在");
        }
        HealthRecord record = buildAndInsertRecord(device.getElderlyId(), type, request.systolic(),
                request.diastolic(), request.valueNum(), measuredAt, RecordSource.DEVICE.name(), null,
                device.getDeviceId());
        return toDeviceResult(record, false);
    }

    @Transactional
    public RecordVO verify(CurrentUser user, Long recordId) {
        if (user == null || user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可核实记录");
        }
        HealthRecord record = recordMapper.selectById(recordId);
        if (record == null) {
            throw BizException.notFound("健康记录不存在");
        }
        accessService.assertAccess(user, record.getElderlyId(), AccessOp.MANAGE);
        if (!Boolean.TRUE.equals(record.getVerified())) {
            recordMapper.update(null, new LambdaUpdateWrapper<HealthRecord>()
                    .eq(HealthRecord::getId, recordId)
                    .set(HealthRecord::getVerified, true)
                    .set(HealthRecord::getVerifiedBy, user.id())
                    .set(HealthRecord::getVerifiedAt, TimeUtil.now()));
            record = recordMapper.selectById(recordId);
        }
        return toVO(record);
    }

    public PageResult<RecordVO> pageVO(CurrentUser user, Long elderlyId, String indicatorTypeRaw,
                                       LocalDate startDate, LocalDate endDate, int page, int size) {
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.READ);
        IndicatorType type = null;
        if (indicatorTypeRaw != null && !indicatorTypeRaw.isBlank()) {
            type = IndicatorType.parse(indicatorTypeRaw);
        }
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<HealthRecord> wrapper = new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getElderlyId, elderlyId)
                .eq(type != null, HealthRecord::getIndicatorType, type == null ? null : type.name())
                .ge(startDate != null, HealthRecord::getMeasuredAt,
                        startDate == null ? null : startDate.atStartOfDay())
                .lt(endDate != null, HealthRecord::getMeasuredAt,
                        endDate == null ? null : endDate.plusDays(1).atStartOfDay());
        long total = recordMapper.selectCount(wrapper);
        long offset = (p - 1L) * s;
        if (offset >= total) return new PageResult<>(List.of(), total, p, s);
        List<HealthRecord> rows = recordMapper.selectList(wrapper.orderByDesc(HealthRecord::getMeasuredAt)
                .orderByDesc(HealthRecord::getId).last("LIMIT " + s + " OFFSET " + offset));
        if (rows.isEmpty()) return new PageResult<>(List.of(), total, p, s);
        Map<Long, HealthAlert> alerts = alertMapper.selectList(new LambdaQueryWrapper<HealthAlert>()
                .in(HealthAlert::getRecordId, rows.stream().map(HealthRecord::getId).toList()))
                .stream().collect(Collectors.toMap(HealthAlert::getRecordId, a -> a));
        Map<Long, UserBrief> users = accessService.findUserBriefs(rows.stream().map(HealthRecord::getRecorderId)
                .filter(Objects::nonNull).distinct().toList());
        List<RecordVO> items = rows.stream().map(row ->
                toVO(row, alerts.get(row.getId()), row.getRecorderId() == null ? null : users.get(row.getRecorderId()))).toList();
        return new PageResult<>(items, total, p, s);
    }

    private HealthRecord buildAndInsertRecord(Long elderlyId, IndicatorType type, Integer systolic,
                                              Integer diastolic, BigDecimal valueNum, LocalDateTime measuredAt,
                                              String source, Long recorderId, String deviceId) {
        validateValues(type, systolic, diastolic, valueNum);
        List<String> details = new ArrayList<>();
        List<String> abnormal = judge(type, elderlyId, systolic, diastolic, valueNum, details);
        String abnormalText = abnormal.isEmpty() ? null : String.join(",", abnormal);
        HealthRecord record = new HealthRecord();
        record.setElderlyId(elderlyId);
        record.setIndicatorType(type.name());
        if (type == IndicatorType.BLOOD_PRESSURE) {
            record.setSystolic(systolic);
            record.setDiastolic(diastolic);
            record.setValueNum(null);
        } else {
            record.setValueNum(valueNum);
        }
        record.setUnit(type.unit());
        record.setMeasuredAt(measuredAt);
        record.setSource(source);
        record.setRecorderId(recorderId);
        record.setDeviceId(deviceId);
        record.setIsAbnormal(!abnormal.isEmpty());
        record.setAbnormalComponents(abnormalText);
        record.setAbnormalDetails(details.isEmpty() ? null : String.join("；", details));
        record.setVerified(false);
        record.setCreatedAt(TimeUtil.now());
        recordMapper.insert(record);
        if (!abnormal.isEmpty()) {
            HealthAlert alert = new HealthAlert();
            alert.setRecordId(record.getId());
            alert.setElderlyId(elderlyId);
            alert.setIndicatorType(type.name());
            alert.setAbnormalComponents(abnormalText);
            alert.setStatus(AlertStatus.PENDING.name());
            alert.setCreatedAt(TimeUtil.now());
            alertMapper.insert(alert);
        }
        return record;
    }

    private void validateValues(IndicatorType type, Integer systolic, Integer diastolic, BigDecimal valueNum) {
        if (type == IndicatorType.BLOOD_PRESSURE) {
            if (systolic == null || diastolic == null) {
                throw BizException.badRequest("血压需填写收缩压和舒张压");
            }
            if (valueNum != null) {
                throw BizException.badRequest("血压无需填写单值");
            }
            if (systolic < 60 || systolic > 260) {
                throw BizException.badRequest("收缩压须在60～260 mmHg之间");
            }
            if (diastolic < 30 || diastolic > 160) {
                throw BizException.badRequest("舒张压须在30～160 mmHg之间");
            }
            if (systolic <= diastolic) {
                throw BizException.badRequest("收缩压必须大于舒张压");
            }
        } else {
            if (systolic != null || diastolic != null) {
                throw BizException.badRequest("该指标只需填写一个数值");
            }
            type.validateValue(valueNum);
        }
    }

    private List<String> judge(IndicatorType type, Long elderlyId, Integer systolic, Integer diastolic,
                               BigDecimal valueNum, List<String> details) {
        List<String> abnormal = new ArrayList<>();
        for (HealthThreshold rule : thresholdService.effectiveEntities(elderlyId, type)) {
            ThresholdComponent component = ThresholdComponent.valueOf(rule.getComponent());
            BigDecimal value = switch (component) {
                case SYSTOLIC -> BigDecimal.valueOf(systolic);
                case DIASTOLIC -> BigDecimal.valueOf(diastolic);
                case SINGLE -> valueNum;
            };
            boolean low = value.compareTo(rule.getLowerLimit()) < 0;
            if (!low && value.compareTo(rule.getUpperLimit()) <= 0) continue;
            abnormal.add(component.name());
            String label = component == ThresholdComponent.SINGLE ? type.displayName() : component.displayName();
            details.add(label + (low ? "偏低" : "偏高") + "（录入时范围 "
                    + rule.getLowerLimit().toPlainString() + "～" + rule.getUpperLimit().toPlainString() + "）");
        }
        return abnormal;
    }

    private HealthRecord findDeviceDuplicate(String deviceId, IndicatorType type, LocalDateTime measuredAt) {
        return recordMapper.selectOne(new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getDeviceId, deviceId)
                .eq(HealthRecord::getIndicatorType, type.name())
                .eq(HealthRecord::getMeasuredAt, measuredAt));
    }

    private DeviceResultVO toDeviceResult(HealthRecord record, boolean duplicate) {
        HealthAlert alert = findAlert(record.getId());
        List<String> components = splitComponents(record.getAbnormalComponents());
        return new DeviceResultVO(record.getId(), duplicate, Boolean.TRUE.equals(record.getIsAbnormal()),
                components, alert == null ? null : alert.getId(), alert == null ? null : alert.getStatus());
    }

    public RecordVO toVO(HealthRecord record) {
        return toVO(record, findAlert(record.getId()), record.getRecorderId() == null
                ? null : accessService.findUserBrief(record.getRecorderId()));
    }

    private RecordVO toVO(HealthRecord record, HealthAlert alert, UserBrief recorder) {
        IndicatorType type = IndicatorType.valueOf(record.getIndicatorType());
        List<String> components = splitComponents(record.getAbnormalComponents());
        return new RecordVO(record.getId(), record.getId(), record.getElderlyId(), record.getIndicatorType(),
                type.displayName(), record.getSystolic(), record.getDiastolic(), record.getValueNum(),
                record.getUnit(), record.getMeasuredAt(), record.getSource(), record.getRecorderId(),
                recorder == null ? null : recorder.realName(), record.getDeviceId(), Boolean.TRUE.equals(record.getIsAbnormal()), components,
                storedDetails(record), Boolean.TRUE.equals(record.getVerified()),
                record.getVerifiedBy(), record.getVerifiedAt(), alert == null ? null : alert.getId(),
                alert == null ? null : alert.getStatus(), record.getCreatedAt());
    }

    private List<String> storedDetails(HealthRecord record) {
        if (!Boolean.TRUE.equals(record.getIsAbnormal())) return List.of();
        if (isBlank(record.getAbnormalDetails())) return List.of("历史异常，未保存当时的阈值和方向");
        return List.of(record.getAbnormalDetails().split("；"));
    }

    private HealthAlert findAlert(Long recordId) {
        return alertMapper.selectOne(new LambdaQueryWrapper<HealthAlert>()
                .eq(HealthAlert::getRecordId, recordId));
    }

    private List<String> splitComponents(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return List.of(raw.split(","));
    }

    private LocalDateTime parseMeasuredAt(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.badRequest("测量时间不能为空");
        }
        String text = raw.trim();
        LocalDateTime result;
        try {
            result = LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            try {
                result = OffsetDateTime.parse(text).atZoneSameInstant(TimeUtil.ZONE).toLocalDateTime();
            } catch (DateTimeParseException ex2) {
                try {
                    result = LocalDateTime.parse(text, SPACE_FORMAT);
                } catch (DateTimeParseException ex3) {
                    throw BizException.badRequest("测量时间格式不正确");
                }
            }
        }
        if (result.isAfter(TimeUtil.now().plusMinutes(5))) {
            throw BizException.badRequest("测量时间不能晚于当前时间");
        }
        return result;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @Override
    public List<RecordDTO> readAll(RecordFilter filter) {
        IndicatorType[] types = filter.indicatorTypes() == null ? null
                : filter.indicatorTypes().toArray(new IndicatorType[0]);
        List<HealthRecord> rows = recordMapper.selectList(new LambdaQueryWrapper<HealthRecord>()
                .select(HealthRecord::getId, HealthRecord::getElderlyId, HealthRecord::getIndicatorType,
                        HealthRecord::getSystolic, HealthRecord::getDiastolic, HealthRecord::getValueNum,
                        HealthRecord::getUnit, HealthRecord::getMeasuredAt, HealthRecord::getSource,
                        HealthRecord::getIsAbnormal, HealthRecord::getAbnormalComponents,
                        HealthRecord::getAbnormalDetails, HealthRecord::getVerified)
                .eq(filter.elderlyId() != null, HealthRecord::getElderlyId, filter.elderlyId())
                .in(types != null && types.length > 0, HealthRecord::getIndicatorType,
                        types == null ? List.of() : java.util.Arrays.stream(types).map(Enum::name).toList())
                .ge(filter.startDate() != null, HealthRecord::getMeasuredAt,
                        filter.startDate() == null ? null : filter.startDate().atStartOfDay())
                .lt(filter.endDate() != null, HealthRecord::getMeasuredAt,
                        filter.endDate() == null ? null : filter.endDate().plusDays(1).atStartOfDay())
                .orderByAsc(HealthRecord::getMeasuredAt).orderByAsc(HealthRecord::getId));
        return rows.stream().map(this::toDTO).toList();
    }

    @Override
    public List<AggDTO> aggregate(RecordFilter filter, Granularity granularity) {
        List<RecordDTO> records = readAll(filter);
        Map<String, AggAcc> acc = new TreeMap<>();
        for (RecordDTO r : records) {
            LocalDate bucket = r.measuredAt().toLocalDate();
            if (granularity == Granularity.WEEK) {
                bucket = bucket.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            }
            if (r.indicatorType() == IndicatorType.BLOOD_PRESSURE) {
                accumulate(acc, bucket.toString(), r.indicatorType(), "SYSTOLIC",
                        BigDecimal.valueOf(r.systolic()), r.isAbnormal() && hasComponent(r, "SYSTOLIC"));
                accumulate(acc, bucket.toString(), r.indicatorType(), "DIASTOLIC",
                        BigDecimal.valueOf(r.diastolic()), r.isAbnormal() && hasComponent(r, "DIASTOLIC"));
            } else {
                accumulate(acc, bucket.toString(), r.indicatorType(), "SINGLE", r.valueNum(),
                        r.isAbnormal() && hasComponent(r, "SINGLE"));
            }
        }
        List<AggDTO> result = new ArrayList<>();
        for (Map.Entry<String, AggAcc> e : acc.entrySet()) {
            AggAcc a = e.getValue();
            result.add(new AggDTO(e.getKey(), a.type, a.component, a.count,
                    a.sum.divide(BigDecimal.valueOf(a.count), 2, RoundingMode.HALF_UP),
                    a.max, a.min, a.abnormalCount));
        }
        return result;
    }

    private boolean hasComponent(RecordDTO r, String component) {
        return r.abnormalComponents() != null && List.of(r.abnormalComponents().split(",")).contains(component);
    }

    private void accumulate(Map<String, AggAcc> acc, String bucket, IndicatorType type, String component,
                            BigDecimal value, boolean abnormal) {
        String key = bucket + "|" + type.name() + "|" + component;
        AggAcc a = acc.get(key);
        if (a == null) {
            a = new AggAcc(type, component);
            acc.put(key, a);
        }
        a.count++;
        a.sum = a.sum.add(value);
        a.min = a.min == null || value.compareTo(a.min) < 0 ? value : a.min;
        a.max = a.max == null || value.compareTo(a.max) > 0 ? value : a.max;
        if (abnormal) {
            a.abnormalCount++;
        }
    }

    private static final class AggAcc {
        private final IndicatorType type;
        private final String component;
        private long count;
        private BigDecimal sum = BigDecimal.ZERO;
        private BigDecimal min;
        private BigDecimal max;
        private long abnormalCount;

        private AggAcc(IndicatorType type, String component) {
            this.type = type;
            this.component = component;
        }
    }

    @Override
    public PageResult<RecordDTO> page(RecordQuery query) {
        int p = Math.max(query.page(), 1);
        int s = query.size() <= 0 ? 10 : Math.min(query.size(), 100);
        List<RecordDTO> all = new ArrayList<>(readAll(new RecordFilter(query.elderlyId(),
                query.indicatorTypes(), query.startDate(), query.endDate())));
        all.sort((a, b) -> {
            int byTime = b.measuredAt().compareTo(a.measuredAt());
            return byTime != 0 ? byTime : Long.compare(b.recordId(), a.recordId());
        });
        return new PageResult<>(PageResult.slice(all, p, s), all.size(), p, s);
    }

    @Override
    public List<ThresholdRule> currentThresholds(Long elderlyId, IndicatorType indicatorType) {
        return thresholdService.rules(elderlyId, indicatorType);
    }

    @Override
    public Map<IndicatorType, List<ThresholdRule>> thresholdsFor(Long elderlyId, List<IndicatorType> types) {
        return thresholdService.rulesFor(elderlyId, types);
    }

    private RecordDTO toDTO(HealthRecord r) {
        return new RecordDTO(r.getId(), r.getElderlyId(), IndicatorType.valueOf(r.getIndicatorType()),
                r.getSystolic(), r.getDiastolic(), r.getValueNum(), r.getUnit(), r.getMeasuredAt(),
                r.getSource(), Boolean.TRUE.equals(r.getIsAbnormal()), r.getAbnormalComponents(),
                Boolean.TRUE.equals(r.getVerified()), storedDetails(r));
    }
}
