package com.eldercare.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.message.dto.MessageDtos.ContactVO;
import com.eldercare.message.dto.MessageDtos.MessageSendRequest;
import com.eldercare.message.dto.MessageDtos.MessageVO;
import com.eldercare.message.dto.MessageDtos.ReadResultVO;
import com.eldercare.message.dto.MessageDtos.UnreadCountVO;
import com.eldercare.message.entity.ChatMessage;
import com.eldercare.message.entity.ChatSession;
import com.eldercare.message.entity.FileAsset;
import com.eldercare.message.mapper.ChatMessageMapper;
import com.eldercare.message.mapper.ChatSessionMapper;
import com.eldercare.message.mapper.FileAssetMapper;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    private final ChatSessionMapper sessionMapper;
    private final ChatMessageMapper messageMapper;
    private final FileAssetMapper fileAssetMapper;
    private final RelationQueryGateway relationGateway;

    public ChatService(ChatSessionMapper sessionMapper, ChatMessageMapper messageMapper,
                       FileAssetMapper fileAssetMapper, RelationQueryGateway relationGateway) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.fileAssetMapper = fileAssetMapper;
        this.relationGateway = relationGateway;
    }

    public List<ContactVO> contacts(CurrentUser user) {
        requireChatRole(user);
        List<Long> ids = relationGateway.listContactIds(user.id());
        Map<Long, UserBrief> briefs = relationGateway.findUserBriefs(ids);
        List<ContactVO> result = new ArrayList<>();
        for (Long peerId : ids) {
            UserBrief brief = briefs.get(peerId);
            if (brief == null || brief.role() == Role.ADMIN) {
                continue;
            }
            ChatSession session = findSession(user.id(), peerId);
            String preview = null;
            LocalDateTime lastAt = null;
            long unread = 0;
            if (session != null) {
                lastAt = session.getLastMessageAt();
                ChatMessage last = messageMapper.selectOne(new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, session.getId())
                        .orderByDesc(ChatMessage::getCreatedAt).orderByDesc(ChatMessage::getId).last("LIMIT 1"));
                if (last != null) {
                    preview = previewOf(last);
                }
                unread = messageMapper.selectCount(new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, session.getId())
                        .eq(ChatMessage::getReceiverId, user.id())
                        .eq(ChatMessage::getReadStatus, 0));
            }
            result.add(new ContactVO(peerId, brief.realName(), brief.role().name(),
                    session == null ? null : session.getId(), preview, lastAt, unread));
        }
        result.sort(Comparator.comparing(ContactVO::lastMessageAt,
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(ContactVO::name));
        return result;
    }

    public PageResult<MessageVO> messages(CurrentUser user, Long peerId, int page, int size,
                                          Long beforeId, Long afterId, boolean latest) {
        if ((beforeId != null && afterId != null) || (latest && afterId != null)) {
            throw BizException.badRequest("消息分页方向冲突");
        }
        requireChatRole(user);
        validatePeer(user, peerId);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        ChatSession session = findSession(user.id(), peerId);
        if (session == null) {
            return new PageResult<>(List.of(), 0, p, s);
        }
        var query = new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, session.getId())
                .lt(beforeId != null, ChatMessage::getId, beforeId)
                .gt(afterId != null, ChatMessage::getId, afterId);
        // Empty incremental polls should need only one indexed read.
        if (afterId != null && p == 1) {
            List<ChatMessage> fresh = messageMapper.selectList(query.orderByAsc(ChatMessage::getId)
                    .last("LIMIT " + s));
            if (fresh.size() < s) {
                return new PageResult<>(fresh.stream().map(this::toVO).toList(), fresh.size(), p, s);
            }
            long remaining = messageMapper.selectCount(new LambdaQueryWrapper<ChatMessage>()
                    .eq(ChatMessage::getSessionId, session.getId())
                    .gt(ChatMessage::getId, afterId));
            return new PageResult<>(fresh.stream().map(this::toVO).toList(), remaining, p, s);
        }
        long total = messageMapper.selectCount(query);
        boolean reverse = beforeId != null || latest;
        if (reverse) query.orderByDesc(ChatMessage::getId);
        else if (afterId != null) query.orderByAsc(ChatMessage::getId);
        else query.orderByAsc(ChatMessage::getCreatedAt).orderByAsc(ChatMessage::getId);
        List<ChatMessage> rows = messageMapper.selectList(query.last("LIMIT " + s + " OFFSET " + (p - 1L) * s));
        if (reverse) java.util.Collections.reverse(rows);
        return new PageResult<>(rows.stream().map(this::toVO).toList(), total, p, s);
    }

    @Transactional
    public MessageVO send(CurrentUser user, Long peerId, MessageSendRequest request) {
        requireChatRole(user);
        validatePeer(user, peerId);
        if (request == null) {
            throw BizException.badRequest("请填写消息内容");
        }
        String msgType = request.msgType() == null ? "" : request.msgType().trim().toUpperCase(Locale.ROOT);
        String content = null;
        Long fileId = null;
        Integer duration = null;
        if ("TEXT".equals(msgType)) {
            if (request.content() == null || request.content().trim().isEmpty()) {
                throw BizException.badRequest("消息内容不能为空");
            }
            content = request.content().trim();
            if (content.length() > 2000) {
                throw BizException.badRequest("文字消息不能超过2000个字符");
            }
        } else if ("IMAGE".equals(msgType) || "VOICE".equals(msgType)) {
            fileId = resolveFileId(request.fileId(), request.fileUrl());
            FileAsset asset = fileAssetMapper.selectById(fileId);
            if (asset == null) {
                throw BizException.badRequest("附件不存在");
            }
            if (!asset.getUploaderId().equals(user.id())) {
                throw BizException.forbidden("只能发送自己上传的附件");
            }
            if ("IMAGE".equals(msgType)) {
                if (!"IMAGE".equals(asset.getMediaType())) {
                    throw BizException.badRequest("该附件不是图片");
                }
            } else {
                if (!"VOICE".equals(asset.getMediaType())) {
                    throw BizException.badRequest("该附件不是语音");
                }
                if (request.duration() == null || request.duration() < 1 || request.duration() > 300) {
                    throw BizException.badRequest("语音时长须为1～300秒");
                }
                duration = request.duration();
            }
        } else {
            throw BizException.badRequest("消息类型不合法");
        }
        ChatSession session = getOrCreateSession(user.id(), peerId);
        LocalDateTime now = TimeUtil.now();
        ChatMessage message = new ChatMessage();
        message.setSessionId(session.getId());
        message.setSenderId(user.id());
        message.setReceiverId(peerId);
        message.setMsgType(msgType);
        message.setContent(content);
        message.setFileId(fileId);
        message.setDuration(duration);
        message.setReadStatus(0);
        message.setCreatedAt(now);
        messageMapper.insert(message);
        sessionMapper.update(null, new LambdaUpdateWrapper<ChatSession>()
                .eq(ChatSession::getId, session.getId())
                .set(ChatSession::getLastMessageAt, now)
                .set(ChatSession::getUpdatedAt, now));
        return toVO(message);
    }

    @Transactional
    public ReadResultVO markRead(CurrentUser user, Long peerId, List<Long> ids) {
        requireChatRole(user);
        validatePeer(user, peerId);
        ChatSession session = findSession(user.id(), peerId);
        if (session == null) {
            return new ReadResultVO(0);
        }
        if (ids == null || ids.isEmpty() || ids.size() > 100) {
            throw BizException.badRequest("请指定本次已展示的 1 至 100 条消息");
        }
        int updated = messageMapper.markSessionRead(session.getId(), user.id(), TimeUtil.now(), ids);
        return new ReadResultVO(updated);
    }

    public List<Long> receipts(CurrentUser user, Long peerId, List<Long> ids) {
        requireChatRole(user);
        validatePeer(user, peerId);
        if (ids.isEmpty() || ids.size() > 100) throw BizException.badRequest("请指定 1 至 100 条消息");
        return messageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .select(ChatMessage::getId)
                .eq(ChatMessage::getSenderId, user.id())
                .eq(ChatMessage::getReceiverId, peerId)
                .eq(ChatMessage::getReadStatus, 1)
                .in(ChatMessage::getId, ids)).stream().map(ChatMessage::getId).toList();
    }

    public UnreadCountVO unreadCount(CurrentUser user) {
        requireChatRole(user);
        long count = messageMapper.selectCount(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getReceiverId, user.id())
                .eq(ChatMessage::getReadStatus, 0));
        return new UnreadCountVO(count);
    }

    private void validatePeer(CurrentUser user, Long peerId) {
        if (peerId == null) {
            throw BizException.badRequest("联系人不能为空");
        }
        if (user.id().equals(peerId)) {
            throw BizException.badRequest("不能与自己建立会话");
        }
        if (!relationGateway.canChat(user.id(), peerId)) {
            throw BizException.forbidden("当前关系不可发起或访问会话");
        }
    }

    private void requireChatRole(CurrentUser user) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() == Role.ADMIN) {
            throw BizException.forbidden("管理员不进入会话");
        }
    }

    private ChatSession findSession(Long a, Long b) {
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        return sessionMapper.selectOne(new LambdaQueryWrapper<ChatSession>()
                .eq(ChatSession::getUserAId, low)
                .eq(ChatSession::getUserBId, high));
    }

    private ChatSession getOrCreateSession(Long a, Long b) {
        ChatSession existing = findSession(a, b);
        if (existing != null) {
            return existing;
        }
        ChatSession session = new ChatSession();
        session.setUserAId(Math.min(a, b));
        session.setUserBId(Math.max(a, b));
        session.setCreatedAt(TimeUtil.now());
        session.setUpdatedAt(TimeUtil.now());
        try {
            sessionMapper.insert(session);
            return session;
        } catch (DuplicateKeyException ex) {
            ChatSession raced = findSession(a, b);
            if (raced == null) {
                throw ex;
            }
            return raced;
        }
    }

    private Long resolveFileId(Long fileId, String fileUrl) {
        if (fileId != null) {
            return fileId;
        }
        if (fileUrl != null && !fileUrl.isBlank()) {
            String trimmed = fileUrl.trim();
            int slash = trimmed.lastIndexOf('/');
            String tail = slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
            if (tail.matches("\\d+")) {
                return Long.parseLong(tail);
            }
        }
        throw BizException.badRequest("媒体消息必须上传附件");
    }

    private MessageVO toVO(ChatMessage m) {
        Long fileId = m.getFileId();
        String fileUrl = fileId == null ? null : "/api/message/files/" + fileId;
        return new MessageVO(m.getId(), m.getSessionId(), m.getSenderId(), m.getReceiverId(), m.getMsgType(),
                m.getContent(), fileId, fileUrl, m.getDuration(),
                m.getReadStatus() == null ? 0 : m.getReadStatus(), m.getReadAt(), m.getCreatedAt());
    }

    private String previewOf(ChatMessage m) {
        if ("TEXT".equals(m.getMsgType())) {
            String content = m.getContent() == null ? "" : m.getContent();
            return content.length() > 30 ? content.substring(0, 30) + "..." : content;
        }
        return "IMAGE".equals(m.getMsgType()) ? "[图片]" : "[语音]";
    }
}
