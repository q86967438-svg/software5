package com.eldercare.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.message.dto.MessageDtos.NoticeUnreadVO;
import com.eldercare.message.dto.MessageDtos.ReportNoticeCommand;
import com.eldercare.message.dto.MessageDtos.ReportNoticeResult;
import com.eldercare.message.dto.MessageDtos.ReportNoticeVO;
import com.eldercare.message.entity.ReportNotice;
import com.eldercare.message.mapper.ReportNoticeMapper;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportNoticeService {
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";

    private final ReportNoticeMapper noticeMapper;
    private final RelationQueryGateway relationGateway;

    public ReportNoticeService(ReportNoticeMapper noticeMapper, RelationQueryGateway relationGateway) {
        this.noticeMapper = noticeMapper;
        this.relationGateway = relationGateway;
    }

    /**
     * 幂等投递：同一 (reportId, receiverId) 或 pushRecordId 只保留一条通知。
     * 已 SENT 时直接返回原结果；FAILED 时允许重试并递增 retryCount。
     */
    @Transactional
    public synchronized ReportNoticeResult deliver(ReportNoticeCommand command) {
        if (command == null || command.reportId() == null || command.elderlyId() == null
                || command.receiverId() == null || command.pushRecordId() == null) {
            throw BizException.badRequest("通知参数不完整");
        }
        String title = command.title() == null ? "" : command.title().trim();
        String summary = command.summary() == null ? "" : command.summary().trim();
        if (title.isEmpty() || title.length() > 120) {
            throw BizException.badRequest("通知标题不能为空且不超过120个字符");
        }
        if (summary.isEmpty() || summary.length() > 500) {
            throw BizException.badRequest("通知摘要不能为空且不超过500个字符");
        }
        ReportNotice byPush = noticeMapper.selectOne(new LambdaQueryWrapper<ReportNotice>()
                .eq(ReportNotice::getPushRecordId, command.pushRecordId()));
        if (byPush != null) {
            if (SENT.equals(byPush.getSendStatus())) {
                return resultOf(byPush);
            }
            return retryExisting(byPush, command);
        }
        ReportNotice existing = noticeMapper.selectOne(new LambdaQueryWrapper<ReportNotice>()
                .eq(ReportNotice::getReportId, command.reportId())
                .eq(ReportNotice::getReceiverId, command.receiverId()));
        if (existing != null) {
            if (SENT.equals(existing.getSendStatus())) {
                return resultOf(existing);
            }
            return retryExisting(existing, command);
        }
        boolean ok = relationGateway.isReportReceiver(command.receiverId(), command.elderlyId());
        LocalDateTime now = TimeUtil.now();
        ReportNotice notice = new ReportNotice();
        notice.setNoticeType("HEALTH_REPORT");
        notice.setReportId(command.reportId());
        notice.setPushRecordId(command.pushRecordId());
        notice.setElderlyId(command.elderlyId());
        notice.setReceiverId(command.receiverId());
        notice.setTitle(title);
        notice.setSummary(summary);
        notice.setSendStatus(ok ? SENT : FAILED);
        notice.setFailReason(ok ? null : "接收人与该老人无有效关系");
        notice.setReadStatus(0);
        notice.setRetryCount(0);
        notice.setSentAt(ok ? now : null);
        notice.setCreatedAt(now);
        notice.setUpdatedAt(now);
        noticeMapper.insert(notice);
        return resultOf(notice);
    }

    private ReportNoticeResult retryExisting(ReportNotice existing, ReportNoticeCommand command) {
        boolean ok = relationGateway.isReportReceiver(command.receiverId(), command.elderlyId());
        LocalDateTime now = TimeUtil.now();
        String failReason = ok ? null : "接收人与该老人无有效关系";
        noticeMapper.update(null, new LambdaUpdateWrapper<ReportNotice>()
                .eq(ReportNotice::getId, existing.getId())
                .set(ReportNotice::getTitle, command.title().trim())
                .set(ReportNotice::getSummary, command.summary().trim())
                .set(ReportNotice::getSendStatus, ok ? SENT : FAILED)
                .set(ReportNotice::getFailReason, failReason)
                .set(ReportNotice::getSentAt, ok ? now : null)
                .set(ReportNotice::getRetryCount, (existing.getRetryCount() == null ? 0 : existing.getRetryCount()) + 1)
                .set(ReportNotice::getUpdatedAt, now));
        ReportNotice updated = noticeMapper.selectById(existing.getId());
        return resultOf(updated);
    }

    public PageResult<ReportNoticeVO> listMine(CurrentUser user, int page, int size) {
        requireRecipientRole(user);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<ReportNotice> all = noticeMapper.selectList(new LambdaQueryWrapper<ReportNotice>()
                .eq(ReportNotice::getReceiverId, user.id())
                .eq(ReportNotice::getSendStatus, SENT)
                .orderByDesc(ReportNotice::getCreatedAt).orderByDesc(ReportNotice::getId));
        int from = Math.min((p - 1) * s, all.size());
        int to = Math.min(from + s, all.size());
        return new PageResult<>(all.subList(from, to).stream().map(this::toVO).toList(), all.size(), p, s);
    }

    public NoticeUnreadVO unreadCount(CurrentUser user) {
        requireRecipientRole(user);
        long count = noticeMapper.selectCount(new LambdaQueryWrapper<ReportNotice>()
                .eq(ReportNotice::getReceiverId, user.id())
                .eq(ReportNotice::getSendStatus, SENT)
                .eq(ReportNotice::getReadStatus, 0));
        return new NoticeUnreadVO(count);
    }

    @Transactional
    public ReportNoticeVO markRead(CurrentUser user, Long noticeId) {
        requireRecipientRole(user);
        ReportNotice notice = noticeId == null ? null : noticeMapper.selectById(noticeId);
        if (notice == null) {
            throw BizException.notFound("通知不存在");
        }
        if (!notice.getReceiverId().equals(user.id())) {
            throw BizException.forbidden("无权操作该通知");
        }
        if (!SENT.equals(notice.getSendStatus())) {
            throw BizException.notFound("通知不存在");
        }
        if (notice.getReadStatus() == null || notice.getReadStatus() == 0) {
            noticeMapper.update(null, new LambdaUpdateWrapper<ReportNotice>()
                    .eq(ReportNotice::getId, noticeId)
                    .set(ReportNotice::getReadStatus, 1)
                    .set(ReportNotice::getReadAt, TimeUtil.now())
                    .set(ReportNotice::getUpdatedAt, TimeUtil.now()));
            notice = noticeMapper.selectById(noticeId);
        }
        return toVO(notice);
    }

    private void requireRecipientRole(CurrentUser user) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() == Role.ADMIN) {
            throw BizException.forbidden("管理员不可查看报告通知");
        }
    }

    private ReportNoticeResult resultOf(ReportNotice notice) {
        return new ReportNoticeResult(notice.getId(), notice.getSendStatus(), notice.getFailReason());
    }

    private ReportNoticeVO toVO(ReportNotice n) {
        return new ReportNoticeVO(n.getId(), n.getNoticeType(), n.getReportId(), n.getPushRecordId(),
                n.getElderlyId(), n.getReceiverId(), n.getTitle(), n.getSummary(), n.getSendStatus(),
                n.getFailReason(), n.getReadStatus() == null ? 0 : n.getReadStatus(), n.getReadAt(),
                n.getRetryCount() == null ? 0 : n.getRetryCount(), n.getSentAt(), n.getCreatedAt());
    }
}