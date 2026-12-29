package com.eldercare.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.message.dto.MessageDtos.AnnouncementRequest;
import com.eldercare.message.dto.MessageDtos.AnnouncementSummaryVO;
import com.eldercare.message.dto.MessageDtos.AnnouncementVO;
import com.eldercare.message.entity.Announcement;
import com.eldercare.message.mapper.AnnouncementMapper;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnnouncementService {
    public static final String CATEGORY_NOTICE = "NOTICE";
    public static final String CATEGORY_KNOWLEDGE = "KNOWLEDGE";
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";

    private final AnnouncementMapper mapper;
    private final RelationQueryGateway relationGateway;

    public AnnouncementService(AnnouncementMapper mapper, RelationQueryGateway relationGateway) {
        this.mapper = mapper;
        this.relationGateway = relationGateway;
    }

    public PageResult<AnnouncementSummaryVO> listPublished(String categoryRaw, String keyword, int page, int size) {
        String category = normalizeCategory(categoryRaw, true);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getStatus, STATUS_PUBLISHED)
                .eq(Announcement::getDeleted, false)
                .eq(category != null, Announcement::getCategory, category);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Announcement::getTitle, keyword.trim())
                    .or().like(Announcement::getContent, keyword.trim()));
        }
        wrapper.orderByDesc(Announcement::getPublishTime).orderByDesc(Announcement::getId);
        return pageSummary(mapper.selectList(wrapper), p, s);
    }

    public PageResult<AnnouncementSummaryVO> adminList(String statusRaw, String categoryRaw, String keyword,
                                                      int page, int size) {
        String category = normalizeCategory(categoryRaw, true);
        String status = normalizeStatus(statusRaw, true);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getDeleted, false)
                .eq(category != null, Announcement::getCategory, category)
                .eq(status != null, Announcement::getStatus, status);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Announcement::getTitle, keyword.trim())
                    .or().like(Announcement::getContent, keyword.trim()));
        }
        wrapper.orderByDesc(Announcement::getUpdatedAt).orderByDesc(Announcement::getId);
        return pageSummary(mapper.selectList(wrapper), p, s);
    }

    @Transactional
    public AnnouncementVO detail(CurrentUser user, Long id) {
        Announcement a = requireExisting(id);
        if (STATUS_DRAFT.equals(a.getStatus())) {
            requireAdmin(user);
        }
        if (STATUS_PUBLISHED.equals(a.getStatus())) {
            mapper.incrementViewCount(id);
            a = mapper.selectById(id);
        }
        return toVO(a, relationGateway.findUserBrief(a.getAuthorId()));
    }

    @Transactional
    public AnnouncementVO create(CurrentUser user, AnnouncementRequest request) {
        requireAdmin(user);
        validateRequest(request);
        Announcement a = new Announcement();
        a.setTitle(request.title().trim());
        a.setCategory(request.category().trim().toUpperCase(Locale.ROOT));
        a.setContent(request.content().trim());
        a.setStatus(STATUS_DRAFT);
        a.setAuthorId(user.id());
        a.setViewCount(0);
        a.setCreatedAt(TimeUtil.now());
        a.setUpdatedAt(TimeUtil.now());
        a.setDeleted(false);
        mapper.insert(a);
        return toVO(a, relationGateway.findUserBrief(a.getAuthorId()));
    }

    @Transactional
    public AnnouncementVO update(CurrentUser user, Long id, AnnouncementRequest request) {
        requireAdmin(user);
        requireExisting(id);
        validateRequest(request);
        mapper.update(null, new LambdaUpdateWrapper<Announcement>()
                .eq(Announcement::getId, id)
                .eq(Announcement::getDeleted, false)
                .set(Announcement::getTitle, request.title().trim())
                .set(Announcement::getCategory, request.category().trim().toUpperCase(Locale.ROOT))
                .set(Announcement::getContent, request.content().trim())
                .set(Announcement::getUpdatedAt, TimeUtil.now()));
        Announcement updated = mapper.selectById(id);
        return toVO(updated, relationGateway.findUserBrief(updated.getAuthorId()));
    }

    @Transactional
    public AnnouncementVO publish(CurrentUser user, Long id) {
        requireAdmin(user);
        requireExisting(id);
        int updated = mapper.publish(id, TimeUtil.now());
        if (updated == 0) {
            Announcement current = mapper.selectById(id);
            if (current == null || Boolean.TRUE.equals(current.getDeleted())) {
                throw BizException.notFound("公告不存在");
            }
            throw BizException.badRequest("该公告已发布");
        }
        Announcement a = mapper.selectById(id);
        return toVO(a, relationGateway.findUserBrief(a.getAuthorId()));
    }

    @Transactional
    public void delete(CurrentUser user, Long id) {
        requireAdmin(user);
        int updated = mapper.softDelete(id, TimeUtil.now());
        if (updated == 0) {
            throw BizException.notFound("公告不存在");
        }
    }

    private PageResult<AnnouncementSummaryVO> pageSummary(List<Announcement> all, int p, int s) {
        int from = Math.min((p - 1) * s, all.size());
        int to = Math.min(from + s, all.size());
        List<Announcement> slice = all.subList(from, to);
        Map<Long, UserBrief> authors = relationGateway.findUserBriefs(
                slice.stream().map(Announcement::getAuthorId).toList());
        List<AnnouncementSummaryVO> items = slice.stream().map(a -> {
            UserBrief author = authors.get(a.getAuthorId());
            return new AnnouncementSummaryVO(a.getId(), a.getTitle(), a.getCategory(),
                    categoryName(a.getCategory()), a.getStatus(), statusName(a.getStatus()), a.getAuthorId(),
                    author == null ? null : author.realName(), a.getViewCount(), a.getPublishTime(),
                    a.getUpdatedAt());
        }).toList();
        return new PageResult<>(items, all.size(), p, s);
    }

    private Announcement requireExisting(Long id) {
        Announcement a = id == null ? null : mapper.selectById(id);
        if (a == null || Boolean.TRUE.equals(a.getDeleted())) {
            throw BizException.notFound("公告不存在");
        }
        return a;
    }

    private void validateRequest(AnnouncementRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写公告内容");
        }
        if (request.title() == null || request.title().trim().isEmpty()) {
            throw BizException.badRequest("标题不能为空");
        }
        if (request.title().trim().length() > 120) {
            throw BizException.badRequest("标题不能超过120个字符");
        }
        if (request.content() == null || request.content().trim().isEmpty()) {
            throw BizException.badRequest("正文不能为空");
        }
        if (request.content().trim().length() > 20000) {
            throw BizException.badRequest("正文内容过长");
        }
        if (normalizeCategory(request.category(), false) == null) {
            throw BizException.badRequest("公告分类不合法");
        }
    }

    private void requireAdmin(CurrentUser user) {
        if (user == null || user.role() != Role.ADMIN) {
            throw BizException.forbidden("仅管理员可管理公告");
        }
    }

    private String normalizeCategory(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) {
                return null;
            }
            throw BizException.badRequest("公告分类不能为空");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORY_NOTICE.equals(value) && !CATEGORY_KNOWLEDGE.equals(value)) {
            throw BizException.badRequest("公告分类不合法");
        }
        return value;
    }

    private String normalizeStatus(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) {
                return null;
            }
            throw BizException.badRequest("公告状态不能为空");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_DRAFT.equals(value) && !STATUS_PUBLISHED.equals(value)) {
            throw BizException.badRequest("公告状态不合法");
        }
        return value;
    }

    private AnnouncementVO toVO(Announcement a, UserBrief author) {
        return new AnnouncementVO(a.getId(), a.getTitle(), a.getCategory(), categoryName(a.getCategory()),
                a.getContent(), a.getStatus(), statusName(a.getStatus()), a.getAuthorId(),
                author == null ? null : author.realName(), a.getViewCount(), a.getPublishTime(),
                a.getCreatedAt(), a.getUpdatedAt());
    }

    private String categoryName(String category) {
        return CATEGORY_NOTICE.equals(category) ? "公告" : "健康知识";
    }

    private String statusName(String status) {
        return STATUS_PUBLISHED.equals(status) ? "已发布" : "草稿";
    }
}