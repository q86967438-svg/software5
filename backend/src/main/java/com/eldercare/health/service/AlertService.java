package com.eldercare.health.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.dto.HealthDtos.AlertActionRequest;
import com.eldercare.health.dto.HealthDtos.AlertDetailVO;
import com.eldercare.health.dto.HealthDtos.AlertSummaryVO;
import com.eldercare.health.dto.HealthDtos.RecordVO;
import com.eldercare.health.dto.HealthDtos.WorkbenchElderVO;
import com.eldercare.health.dto.HealthDtos.WorkbenchVO;
import com.eldercare.health.entity.HealthAlert;
import com.eldercare.health.entity.HealthRecord;
import com.eldercare.health.enums.AlertStatus;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.mapper.HealthAlertMapper;
import com.eldercare.health.mapper.HealthRecordMapper;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertService {
    private final HealthAlertMapper alertMapper;
    private final HealthRecordMapper recordMapper;
    private final HealthRecordService recordService;
    private final AccessService accessService;

    public AlertService(HealthAlertMapper alertMapper, HealthRecordMapper recordMapper,
                        HealthRecordService recordService, AccessService accessService) {
        this.alertMapper = alertMapper;
        this.recordMapper = recordMapper;
        this.recordService = recordService;
        this.accessService = accessService;
    }

    public PageResult<AlertSummaryVO> list(CurrentUser user, Long elderlyId, String statusRaw,
                                           LocalDate startDate, LocalDate endDate, int page, int size) {
        requireDoctor(user);
        AlertStatus status = statusRaw == null || statusRaw.isBlank() ? null : AlertStatus.parse(statusRaw);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        List<Long> scope;
        if (elderlyId != null) {
            if (!accessService.userExists(elderlyId)) {
                throw BizException.notFound("老人不存在");
            }
            accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
            scope = List.of(elderlyId);
        } else {
            scope = accessService.listElderlyIdsOfDoctor(user.id());
        }
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        if (scope.isEmpty()) {
            return new PageResult<>(List.of(), 0, p, s);
        }
        List<HealthAlert> all = alertMapper.selectList(new LambdaQueryWrapper<HealthAlert>()
                .in(HealthAlert::getElderlyId, scope)
                .eq(status != null, HealthAlert::getStatus, status == null ? null : status.name())
                .ge(startDate != null, HealthAlert::getCreatedAt,
                        startDate == null ? null : startDate.atStartOfDay())
                .lt(endDate != null, HealthAlert::getCreatedAt,
                        endDate == null ? null : endDate.plusDays(1).atStartOfDay())
                .orderByDesc(HealthAlert::getCreatedAt)
                .orderByDesc(HealthAlert::getId));
        int from = Math.min((p - 1) * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<Long, UserBrief> elders = accessService.findUserBriefs(
                all.subList(from, to).stream().map(HealthAlert::getElderlyId).toList());
        Map<Long, UserBrief> handlers = accessService.findUserBriefs(
                all.subList(from, to).stream().map(HealthAlert::getHandledBy).filter(java.util.Objects::nonNull).toList());
        List<AlertSummaryVO> items = all.subList(from, to).stream()
                .map(a -> toSummary(a, elders.get(a.getElderlyId()), handlers.get(a.getHandledBy()))).toList();
        return new PageResult<>(items, all.size(), p, s);
    }

    public AlertDetailVO detail(CurrentUser user, Long alertId) {
        HealthAlert alert = requireDoctorAlert(user, alertId);
        HealthRecord record = recordMapper.selectById(alert.getRecordId());
        if (record == null) {
            throw BizException.notFound("健康记录不存在");
        }
        return new AlertDetailVO(toSummary(alert, accessService.findUserBrief(alert.getElderlyId()),
                alert.getHandledBy() == null ? null : accessService.findUserBrief(alert.getHandledBy())),
                recordService.toVO(record));
    }

    @Transactional
    public AlertDetailVO markViewed(CurrentUser user, Long alertId) {
        HealthAlert alert = requireDoctorAlert(user, alertId);
        if (AlertStatus.PENDING.name().equals(alert.getStatus())) {
            alertMapper.markViewed(alertId, TimeUtil.now());
        }
        return detail(user, alertId);
    }

    @Transactional
    public AlertDetailVO handle(CurrentUser user, Long alertId, AlertActionRequest request, boolean ignored) {
        HealthAlert alert = requireDoctorAlert(user, alertId);
        String note = request == null || request.note() == null ? "" : request.note().trim();
        if (note.isEmpty()) {
            throw BizException.badRequest("处理意见不能为空");
        }
        if (note.length() > 500) {
            throw BizException.badRequest("处理意见不能超过500个字符");
        }
        AlertStatus target = ignored ? AlertStatus.IGNORED : AlertStatus.HANDLED;
        if (!AlertStatus.VIEWED.name().equals(alert.getStatus())) {
            throw BizException.conflict("仅已查看状态的预警可处理或忽略");
        }
        int updated = alertMapper.handleTerminal(alertId, target.name(), note, user.id(), TimeUtil.now());
        if (updated == 0) {
            throw BizException.conflict("预警状态已变化，请刷新后重试");
        }
        return detail(user, alertId);
    }

    public WorkbenchVO workbench(CurrentUser user) {
        requireDoctor(user);
        List<Long> ids = accessService.listElderlyIdsOfDoctor(user.id());
        Map<Long, UserBrief> briefs = accessService.findUserBriefs(ids);
        List<WorkbenchElderVO> elders = new ArrayList<>();
        long totalPending = 0;
        for (Long id : ids) {
            UserBrief brief = briefs.get(id);
            long pending = alertMapper.selectCount(new LambdaQueryWrapper<HealthAlert>()
                    .eq(HealthAlert::getElderlyId, id)
                    .in(HealthAlert::getStatus, AlertStatus.PENDING.name(), AlertStatus.VIEWED.name()));
            totalPending += pending;
            elders.add(new WorkbenchElderVO(id, brief == null ? "未知老人" : brief.realName(), pending));
        }
        elders.sort(Comparator.comparingLong(WorkbenchElderVO::pendingAlertCount).reversed());
        return new WorkbenchVO(elders, totalPending, elders.size());
    }

    private HealthAlert requireDoctorAlert(CurrentUser user, Long alertId) {
        requireDoctor(user);
        HealthAlert alert = alertMapper.selectById(alertId);
        if (alert == null) {
            throw BizException.notFound("预警不存在");
        }
        accessService.assertAccess(user, alert.getElderlyId(), AccessOp.MANAGE);
        return alert;
    }

    private void requireDoctor(CurrentUser user) {
        if (user == null || user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可查看预警");
        }
    }

    private AlertSummaryVO toSummary(HealthAlert a, UserBrief elder, UserBrief handler) {
        IndicatorType type = IndicatorType.valueOf(a.getIndicatorType());
        List<String> components = a.getAbnormalComponents() == null || a.getAbnormalComponents().isBlank()
                ? List.of() : List.of(a.getAbnormalComponents().split(","));
        return new AlertSummaryVO(a.getId(), a.getRecordId(), a.getElderlyId(),
                elder == null ? null : elder.realName(), a.getIndicatorType(), type.displayName(), components,
                a.getStatus(), a.getHandleNote(), a.getViewedAt(), a.getHandledBy(),
                handler == null ? null : handler.realName(), a.getHandledAt(), a.getCreatedAt());
    }
}