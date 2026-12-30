package com.eldercare.analysis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.analysis.dto.AnalysisDtos.AnalysisResultVO;
import com.eldercare.analysis.dto.AnalysisDtos.CandidateVO;
import com.eldercare.analysis.dto.AnalysisDtos.PushRecordVO;
import com.eldercare.analysis.dto.AnalysisDtos.PushResultVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportCreateRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportDetailVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportPublishRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportPushRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportRetryRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportSnapshot;
import com.eldercare.analysis.dto.AnalysisDtos.ReportSummaryVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportUpdateRequest;
import com.eldercare.analysis.dto.AnalysisDtos.StatVO;
import com.eldercare.analysis.dto.AnalysisDtos.ThresholdSnapshotVO;
import com.eldercare.analysis.entity.AnalysisReport;
import com.eldercare.analysis.entity.AnalysisReportPush;
import com.eldercare.analysis.mapper.AnalysisReportMapper;
import com.eldercare.analysis.mapper.AnalysisReportPushMapper;
import com.eldercare.analysis.mapper.ReportReadMapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.message.dto.MessageDtos.ReportNoticeCommand;
import com.eldercare.message.dto.MessageDtos.ReportNoticeResult;
import com.eldercare.message.service.ReportNoticeService;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ReportService {
    public static final String DISCLAIMER = "本报告为健康生活建议，不作为诊断依据";
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String PUSH_SENT = "SENT";
    private static final String PUSH_FAILED = "FAILED";
    private static final String PUSH_PENDING = "PENDING";

    private final AnalysisReportMapper reportMapper;
    private final AnalysisReportPushMapper pushMapper;
    private final ReportReadMapper readMapper;
    private final AnalysisQueryService analysisQueryService;
    private final AccessService accessService;
    private final ReportNoticeService noticeService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate deliveryTransaction;

    public ReportService(AnalysisReportMapper reportMapper, AnalysisReportPushMapper pushMapper,
                         ReportReadMapper readMapper, AnalysisQueryService analysisQueryService,
                         AccessService accessService, ReportNoticeService noticeService, ObjectMapper objectMapper,
                         PlatformTransactionManager transactionManager) {
        this.deliveryTransaction = new TransactionTemplate(transactionManager);
        this.reportMapper = reportMapper;
        this.pushMapper = pushMapper;
        this.readMapper = readMapper;
        this.analysisQueryService = analysisQueryService;
        this.accessService = accessService;
        this.noticeService = noticeService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReportDetailVO create(CurrentUser user, ReportCreateRequest request) {
        requireDoctor(user);
        if (request == null || request.elderlyId() == null) {
            throw BizException.badRequest("请选择老人和统计时段");
        }
        Long elderlyId = request.elderlyId();
        requireExistingElder(elderlyId);
        accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
        LocalDate start = request.periodStart();
        LocalDate end = request.periodEnd();
        if (start == null || end == null) {
            throw BizException.badRequest("请选择统计时段");
        }
        if (start.isAfter(end)) {
            throw BizException.badRequest("统计开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > 1825) {
            throw BizException.badRequest("统计时段过长");
        }
        if (request.correctsReportId() != null) {
            AnalysisReport original = reportMapper.selectById(request.correctsReportId());
            if (original == null) {
                throw BizException.notFound("原报告不存在");
            }
            if (!original.getElderlyId().equals(elderlyId)) {
                throw BizException.badRequest("更正报告须针对同一老人");
            }
            if (!STATUS_PUBLISHED.equals(original.getStatus())) {
                throw BizException.badRequest("仅可更正已发布的报告");
            }
        }
        List<IndicatorType> types = analysisQueryService.parseIndicatorList(request.indicatorTypes());
        ReportSnapshot snapshot = analysisQueryService.buildSnapshot(elderlyId, start, end, types);
        long validCount = snapshot.statistics().stream().mapToLong(StatVO::validCount).sum();
        if (validCount == 0) {
            throw BizException.badRequest("统计时段内无健康记录，无法生成报告");
        }
        LocalDateTime now = TimeUtil.now();
        AnalysisReport report = new AnalysisReport();
        report.setElderlyId(elderlyId);
        report.setDoctorId(user.id());
        report.setPeriodStart(start);
        report.setPeriodEnd(end);
        report.setStatSnapshot(json(snapshot));
        report.setThresholdSnapshot(json(snapshot.thresholds()));
        report.setStatus(STATUS_DRAFT);
        report.setVersion(0);
        report.setCorrectsReportId(request.correctsReportId());
        report.setCreatedAt(now);
        report.setUpdatedAt(now);
        reportMapper.insert(report);
        return toDetail(report, user);
    }

    public PageResult<ReportSummaryVO> list(CurrentUser user, Long elderlyFilter, int page, int size) {
        requireNonAdmin(user);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<AnalysisReport> reports;
        Map<Long, AnalysisReportPush> pushByReport = new LinkedHashMap<>();
        if (user.role() == Role.DOCTOR) {
            List<Long> ids = new ArrayList<>(accessService.listElderlyIdsOfDoctor(user.id()));
            if (elderlyFilter != null) {
                requireExistingElder(elderlyFilter);
                accessService.assertAccess(user, elderlyFilter, AccessOp.MANAGE);
                ids = List.of(elderlyFilter);
            }
            if (ids.isEmpty()) {
                return new PageResult<>(List.of(), 0, p, s);
            }
            reports = reportMapper.selectList(new LambdaQueryWrapper<AnalysisReport>()
                    .eq(AnalysisReport::getDoctorId, user.id())
                    .in(AnalysisReport::getElderlyId, ids)
                    .orderByDesc(AnalysisReport::getUpdatedAt)
                    .orderByDesc(AnalysisReport::getReportId));
        } else if (user.role() == Role.ELDER) {
            if (elderlyFilter != null && !elderlyFilter.equals(user.id())) {
                throw BizException.forbidden("无权查看该老人的报告");
            }
            reports = reportMapper.selectList(new LambdaQueryWrapper<AnalysisReport>()
                    .eq(AnalysisReport::getElderlyId, user.id())
                    .eq(AnalysisReport::getStatus, STATUS_PUBLISHED)
                    .orderByDesc(AnalysisReport::getPublishedAt)
                    .orderByDesc(AnalysisReport::getReportId));
        } else if (user.role() == Role.FAMILY) {
            List<Long> bound = new ArrayList<>(accessService.listElderlyIdsOfFamily(user.id()));
            if (elderlyFilter != null) {
                requireExistingElder(elderlyFilter);
                if (!bound.contains(elderlyFilter)) {
                    throw BizException.forbidden("无权查看该老人的报告");
                }
                bound = List.of(elderlyFilter);
            }
            if (bound.isEmpty()) {
                return new PageResult<>(List.of(), 0, p, s);
            }
            List<AnalysisReportPush> pushes = pushMapper.selectList(new LambdaQueryWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getReceiverId, user.id())
                    .eq(AnalysisReportPush::getPushStatus, PUSH_SENT));
            Set<Long> reportIds = new LinkedHashSet<>();
            for (AnalysisReportPush push : pushes) {
                reportIds.add(push.getReportId());
                pushByReport.put(push.getReportId(), push);
            }
            if (reportIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, p, s);
            }
            reports = reportMapper.selectList(new LambdaQueryWrapper<AnalysisReport>()
                    .in(AnalysisReport::getReportId, reportIds)
                    .eq(AnalysisReport::getStatus, STATUS_PUBLISHED)
                    .in(AnalysisReport::getElderlyId, bound)
                    .orderByDesc(AnalysisReport::getPublishedAt)
                    .orderByDesc(AnalysisReport::getReportId));
            List<Long> allowed = accessService.listElderlyIdsOfFamily(user.id());
            reports = reports.stream().filter(r -> allowed.contains(r.getElderlyId())).toList();
        } else {
            throw BizException.forbidden("管理员不可查看报告");
        }
        List<AnalysisReport> slice = PageResult.slice(reports, p, s);
        Set<Long> userIds = new LinkedHashSet<>();
        for (AnalysisReport r : slice) {
            userIds.add(r.getElderlyId());
            userIds.add(r.getDoctorId());
        }
        Map<Long, UserBrief> briefs = accessService.findUserBriefs(userIds);
        List<ReportSummaryVO> items = new ArrayList<>();
        for (AnalysisReport r : slice) {
            UserBrief elder = briefs.get(r.getElderlyId());
            UserBrief doctor = briefs.get(r.getDoctorId());
            AnalysisReportPush push = pushByReport.get(r.getReportId());
            LocalDateTime readAt = null;
            if (user.role() == Role.ELDER || user.role() == Role.FAMILY) {
                readAt = readMapper.findFirstRead(r.getReportId(), user.id());
            }
            items.add(new ReportSummaryVO(r.getReportId(), r.getElderlyId(),
                    elder == null ? null : elder.realName(), r.getDoctorId(),
                    doctor == null ? null : doctor.realName(), r.getPeriodStart(), r.getPeriodEnd(),
                    r.getStatus(), r.getVersion() == null ? 0 : r.getVersion(), r.getCorrectsReportId(),
                    r.getPublishedAt(), r.getCreatedAt(), r.getUpdatedAt(),
                    push == null ? null : push.getPushStatus(), push == null ? null : push.getNoticeId(), readAt));
        }
        return new PageResult<>(items, reports.size(), p, s);
    }

    @Transactional
    public ReportDetailVO detail(CurrentUser user, Long reportId) {
        requireNonAdmin(user);
        AnalysisReport report = requireReport(reportId);
        LocalDateTime readAt = null;
        if (user.role() == Role.DOCTOR) {
            if (!report.getDoctorId().equals(user.id())) {
                throw BizException.forbidden("无权查看该报告");
            }
            if (!accessService.isDoctorOf(user.id(), report.getElderlyId())) {
                throw BizException.forbidden("已解除与该老人的负责关系，无权查看报告");
            }
        } else if (user.role() == Role.ELDER) {
            if (!report.getElderlyId().equals(user.id())) {
                throw BizException.forbidden("无权查看该报告");
            }
            if (!STATUS_PUBLISHED.equals(report.getStatus())) {
                throw BizException.forbidden("报告尚未发布");
            }
            readAt = markRead(reportId, user.id());
        } else if (user.role() == Role.FAMILY) {
            if (!STATUS_PUBLISHED.equals(report.getStatus())) {
                throw BizException.forbidden("报告尚未发布");
            }
            if (!accessService.isFamilyOf(user.id(), report.getElderlyId())) {
                throw BizException.forbidden("无权查看该报告");
            }
            AnalysisReportPush push = pushMapper.selectOne(new LambdaQueryWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getReportId, reportId)
                    .eq(AnalysisReportPush::getReceiverId, user.id())
                    .eq(AnalysisReportPush::getPushStatus, PUSH_SENT));
            if (push == null) {
                throw BizException.forbidden("该报告未向当前账号推送");
            }
            readAt = markRead(reportId, user.id());
        } else {
            throw BizException.forbidden("无权查看该报告");
        }
        return toDetail(report, user, readAt);
    }

    @Transactional
    public ReportDetailVO updateDraft(CurrentUser user, Long reportId, ReportUpdateRequest request) {
        requireDoctor(user);
        AnalysisReport report = requireReport(reportId);
        requireOwnerAndResponsible(report, user);
        if (STATUS_PUBLISHED.equals(report.getStatus())) {
            throw BizException.conflict("已发布报告不可修改，请另发更正报告");
        }
        int currentVersion = report.getVersion() == null ? 0 : report.getVersion();
        if (request == null || request.version() == null) {
            throw BizException.badRequest("请提供报告版本号");
        }
        if (!request.version().equals(currentVersion)) {
            throw BizException.conflict("报告已被修改，请刷新后重试");
        }
        String advice = request == null || request.advice() == null ? null : request.advice().trim();
        if (advice != null && advice.length() > 2000) {
            throw BizException.badRequest("健康建议不能超过2000个字符");
        }
        LocalDateTime now = TimeUtil.now();
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<AnalysisReport>()
                .eq(AnalysisReport::getReportId, reportId)
                .eq(AnalysisReport::getVersion, currentVersion)
                .eq(AnalysisReport::getStatus, STATUS_DRAFT)
                .set(AnalysisReport::getAdvice, advice == null || advice.isEmpty() ? null : advice)
                .set(AnalysisReport::getVersion, currentVersion + 1)
                .set(AnalysisReport::getUpdatedAt, now));
        if (updated == 0) {
            throw BizException.conflict("报告已被修改，请刷新后重试");
        }
        return toDetail(requireReport(reportId), user);
    }

    @Transactional
    public ReportDetailVO publish(CurrentUser user, Long reportId, ReportPublishRequest request) {
        requireDoctor(user);
        AnalysisReport report = requireReport(reportId);
        requireOwnerAndResponsible(report, user);
        if (STATUS_PUBLISHED.equals(report.getStatus())) {
            throw BizException.conflict("报告已发布，请勿重复发布");
        }
        int currentVersion = report.getVersion() == null ? 0 : report.getVersion();
        if (request == null || request.version() == null) {
            throw BizException.badRequest("请提供报告版本号");
        }
        if (!request.version().equals(currentVersion)) {
            throw BizException.conflict("报告已被修改，请刷新后重试");
        }
        String advice = report.getAdvice() == null ? "" : report.getAdvice().trim();
        if (advice.isEmpty()) {
            throw BizException.badRequest("发布前请填写健康建议");
        }
        LocalDateTime now = TimeUtil.now();
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<AnalysisReport>()
                .eq(AnalysisReport::getReportId, reportId)
                .eq(AnalysisReport::getVersion, currentVersion)
                .eq(AnalysisReport::getStatus, STATUS_DRAFT)
                .set(AnalysisReport::getStatus, STATUS_PUBLISHED)
                .set(AnalysisReport::getPublishedAt, now)
                .set(AnalysisReport::getUpdatedAt, now)
                .set(AnalysisReport::getVersion, currentVersion + 1));
        if (updated == 0) {
            throw BizException.conflict("报告状态已变化，请刷新后重试");
        }
        return toDetail(requireReport(reportId), user);
    }

    public synchronized PushResultVO push(CurrentUser user, Long reportId, ReportPushRequest request) {
        requireDoctor(user);
        AnalysisReport report = requireReport(reportId);
        requireOwnerAndResponsible(report, user);
        if (!STATUS_PUBLISHED.equals(report.getStatus())) {
            throw BizException.conflict("报告尚未发布，无法推送");
        }
        List<Long> receiverIds = normalizeReceiverIds(request == null ? null : request.receiverIds());
        if (receiverIds.isEmpty()) {
            throw BizException.badRequest("请选择至少一位接收人");
        }
        List<PushRecordVO> items = new ArrayList<>();
        for (Long receiverId : receiverIds) {
            AnalysisReportPush existing = pushMapper.selectOne(new LambdaQueryWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getReportId, reportId)
                    .eq(AnalysisReportPush::getReceiverId, receiverId));
            if (existing != null) {
                items.add(toPushVO(existing));
                continue;
            }
            LocalDateTime now = TimeUtil.now();
            AnalysisReportPush push = new AnalysisReportPush();
            push.setReportId(reportId);
            push.setReceiverId(receiverId);
            push.setPushStatus(PUSH_PENDING);
            push.setAttempts(1);
            push.setAttemptedAt(now);
            deliverOne(report, push, now);
            items.add(toPushVO(pushMapper.selectById(push.getId())));
        }
        return counts(items);
    }

    public synchronized PushResultVO retry(CurrentUser user, Long reportId, ReportRetryRequest request) {
        requireDoctor(user);
        AnalysisReport report = requireReport(reportId);
        requireOwnerAndResponsible(report, user);
        if (!STATUS_PUBLISHED.equals(report.getStatus())) {
            throw BizException.conflict("报告尚未发布，无法重试推送");
        }
        List<Long> filter = request == null || request.receiverIds() == null
                ? List.of() : normalizeReceiverIds(request.receiverIds());
        List<AnalysisReportPush> failed = pushMapper.selectList(new LambdaQueryWrapper<AnalysisReportPush>()
                .eq(AnalysisReportPush::getReportId, reportId)
                .eq(AnalysisReportPush::getPushStatus, PUSH_FAILED)
                .orderByAsc(AnalysisReportPush::getId));
        List<PushRecordVO> items = new ArrayList<>();
        for (AnalysisReportPush push : failed) {
            if (!filter.isEmpty() && !filter.contains(push.getReceiverId())) {
                continue;
            }
            LocalDateTime now = TimeUtil.now();
            push.setAttempts((push.getAttempts() == null ? 0 : push.getAttempts()) + 1);
            push.setAttemptedAt(now);
            deliverOne(report, push, now);
            items.add(toPushVO(pushMapper.selectById(push.getId())));
        }
        return counts(items);
    }

    public List<PushRecordVO> listPushes(CurrentUser user, Long reportId) {
        requireDoctor(user);
        AnalysisReport report = requireReport(reportId);
        requireOwnerAndResponsible(report, user);
        return pushMapper.selectList(new LambdaQueryWrapper<AnalysisReportPush>()
                        .eq(AnalysisReportPush::getReportId, reportId)
                        .orderByAsc(AnalysisReportPush::getId))
                .stream().map(this::toPushVO).toList();
    }

    public List<CandidateVO> candidates(CurrentUser user, Long elderlyId) {
        requireDoctor(user);
        requireExistingElder(elderlyId);
        accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
        return accessService.listReportCandidates(elderlyId).stream()
                .map(b -> new CandidateVO(b.id(), b.realName(), b.role().name())).toList();
    }

    public AnalysisResultVO analyze(CurrentUser user, Long elderlyId, LocalDate startDate, LocalDate endDate,
                                    Integer period, List<String> indicatorTypes, String granularity,
                                    int page, int size) {
        return analysisQueryService.analyze(user, elderlyId, startDate, endDate, period, indicatorTypes,
                granularity, page, size);
    }

    // Each recipient commits independently. An exception must roll back the notice and its push together.
    private void deliverOne(AnalysisReport report, AnalysisReportPush push, LocalDateTime now) {
        boolean initial = push.getId() == null;
        try {
            deliveryTransaction.executeWithoutResult(status -> {
                if (initial) pushMapper.insert(push);
                attemptDelivery(report, push, now);
            });
        } catch (RuntimeException ex) {
            org.slf4j.LoggerFactory.getLogger(ReportService.class)
                    .warn("Report delivery rolled back ({})", ex.getClass().getSimpleName());
            deliveryTransaction.executeWithoutResult(status -> {
                if (initial) {
                    // The generated key belonged to the rolled-back insert.
                    push.setId(null);
                    pushMapper.insert(push);
                }
                markPushFailed(push, "投递暂时失败，请重试", null);
            });
        }
    }

    private void attemptDelivery(AnalysisReport report, AnalysisReportPush push, LocalDateTime now) {
        boolean candidate = accessService.listReportCandidates(report.getElderlyId()).stream()
                .anyMatch(b -> b.id().equals(push.getReceiverId()));
        if (!candidate) {
            markPushFailed(push, "接收人不在候选范围或关系已解除", null);
            return;
        }
        String title = "健康建议报告（" + report.getPeriodStart() + " 至 " + report.getPeriodEnd() + "）";
        String summary = "您的健康监测阶段报告已生成，请登录查看";
        ReportNoticeResult result = noticeService.deliver(new ReportNoticeCommand(report.getReportId(),
                report.getElderlyId(), push.getReceiverId(), push.getId(), title, summary));
        if (ReportNoticeService.SENT.equals(result.sendStatus())) {
            pushMapper.update(null, new LambdaUpdateWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getId, push.getId())
                    .set(AnalysisReportPush::getPushStatus, PUSH_SENT)
                    .set(AnalysisReportPush::getNoticeId, result.noticeId())
                    .set(AnalysisReportPush::getFailReason, null)
                    .set(AnalysisReportPush::getAttempts, push.getAttempts())
                    .set(AnalysisReportPush::getAttemptedAt, push.getAttemptedAt() == null ? now : push.getAttemptedAt())
                    .set(AnalysisReportPush::getSentAt, now));
        } else {
            markPushFailed(push, result.failReason(), result.noticeId());
        }
    }

    private void markPushFailed(AnalysisReportPush push, String reason, Long noticeId) {
        String safeReason = reason == null ? "推送失败" : reason;
        if (safeReason.length() > 255) {
            safeReason = safeReason.substring(0, 255);
        }
        Long finalNotice = noticeId != null ? noticeId : push.getNoticeId();
        pushMapper.update(null, new LambdaUpdateWrapper<AnalysisReportPush>()
                .eq(AnalysisReportPush::getId, push.getId())
                .set(AnalysisReportPush::getPushStatus, PUSH_FAILED)
                .set(AnalysisReportPush::getNoticeId, finalNotice)
                .set(AnalysisReportPush::getFailReason, safeReason)
                .set(AnalysisReportPush::getAttempts, push.getAttempts())
                .set(AnalysisReportPush::getAttemptedAt,
                        push.getAttemptedAt() == null ? TimeUtil.now() : push.getAttemptedAt())
                .set(AnalysisReportPush::getSentAt, null));
    }

    private PushResultVO counts(List<PushRecordVO> items) {
        int success = (int) items.stream().filter(i -> PUSH_SENT.equals(i.pushStatus())).count();
        int failed = (int) items.stream().filter(i -> PUSH_FAILED.equals(i.pushStatus())).count();
        return new PushResultVO(items, success, failed);
    }

    private List<Long> normalizeReceiverIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        Set<Long> set = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                set.add(id);
            }
        }
        return new ArrayList<>(set);
    }

    private LocalDateTime markRead(Long reportId, Long readerId) {
        LocalDateTime existing = readMapper.findFirstRead(reportId, readerId);
        if (existing != null) {
            return existing;
        }
        LocalDateTime now = TimeUtil.now();
        try {
            readMapper.insertRead(reportId, readerId, now);
        } catch (DuplicateKeyException ignored) {
            // 并发首次阅读只保留最早时间
        }
        return readMapper.findFirstRead(reportId, readerId);
    }

    private ReportDetailVO toDetail(AnalysisReport report, CurrentUser user) {
        LocalDateTime readAt = readMapper.findFirstRead(report.getReportId(), user.id());
        return toDetail(report, user, readAt);
    }

    private ReportDetailVO toDetail(AnalysisReport report, CurrentUser user, LocalDateTime readAt) {
        ReportSnapshot snapshot;
        List<ThresholdSnapshotVO> thresholds;
        try {
            snapshot = objectMapper.readValue(report.getStatSnapshot(), ReportSnapshot.class);
            thresholds = objectMapper.readValue(report.getThresholdSnapshot(),
                    new TypeReference<List<ThresholdSnapshotVO>>() {
                    });
        } catch (Exception ex) {
            throw new BizException(500, "报告快照解析失败");
        }
        Map<Long, UserBrief> briefs = accessService.findUserBriefs(
                List.of(report.getElderlyId(), report.getDoctorId()));
        List<AnalysisReportPush> pushes;
        if (user.role() == Role.DOCTOR) {
            pushes = pushMapper.selectList(new LambdaQueryWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getReportId, report.getReportId())
                    .orderByAsc(AnalysisReportPush::getId));
        } else {
            pushes = pushMapper.selectList(new LambdaQueryWrapper<AnalysisReportPush>()
                    .eq(AnalysisReportPush::getReportId, report.getReportId())
                    .eq(AnalysisReportPush::getReceiverId, user.id())
                    .orderByAsc(AnalysisReportPush::getId));
        }
        List<PushRecordVO> pushVOs = pushes.stream().map(this::toPushVO).toList();
        UserBrief elder = briefs.get(report.getElderlyId());
        UserBrief doctor = briefs.get(report.getDoctorId());
        return new ReportDetailVO(report.getReportId(), report.getElderlyId(),
                elder == null ? null : elder.realName(), report.getDoctorId(),
                doctor == null ? null : doctor.realName(), report.getPeriodStart(), report.getPeriodEnd(),
                report.getStatus(), report.getVersion() == null ? 0 : report.getVersion(),
                report.getCorrectsReportId(), report.getAdvice(), DISCLAIMER, snapshot, thresholds,
                report.getCreatedAt(), report.getUpdatedAt(), report.getPublishedAt(), readAt, pushVOs);
    }

    private PushRecordVO toPushVO(AnalysisReportPush p) {
        UserBrief receiver = accessService.findUserBrief(p.getReceiverId());
        LocalDateTime readAt = readMapper.findFirstRead(p.getReportId(), p.getReceiverId());
        return new PushRecordVO(p.getId(), p.getReportId(), p.getReceiverId(),
                receiver == null ? null : receiver.realName(), receiver == null ? null : receiver.role().name(),
                p.getPushStatus(), p.getNoticeId(), p.getFailReason(),
                p.getAttempts() == null ? 0 : p.getAttempts(), p.getAttemptedAt(), p.getSentAt(), readAt);
    }

    private AnalysisReport requireReport(Long reportId) {
        AnalysisReport report = reportId == null ? null : reportMapper.selectById(reportId);
        if (report == null) {
            throw BizException.notFound("报告不存在");
        }
        return report;
    }

    private void requireOwnerAndResponsible(AnalysisReport report, CurrentUser user) {
        if (!report.getDoctorId().equals(user.id())) {
            throw BizException.forbidden("无权操作该报告");
        }
        if (!accessService.isDoctorOf(user.id(), report.getElderlyId())) {
            throw BizException.forbidden("已解除与该老人的负责关系，无权操作报告");
        }
    }

    private void requireExistingElder(Long elderlyId) {
        if (elderlyId == null) {
            throw BizException.badRequest("请选择老人");
        }
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
    }

    private void requireDoctor(CurrentUser user) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可执行该操作");
        }
    }

    private void requireNonAdmin(CurrentUser user) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() == Role.ADMIN) {
            throw BizException.forbidden("管理员不可查看报告");
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new BizException(500, "报告快照生成失败");
        }
    }
}
