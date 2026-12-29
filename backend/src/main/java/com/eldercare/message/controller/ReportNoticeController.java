package com.eldercare.message.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.message.dto.MessageDtos.NoticeUnreadVO;
import com.eldercare.message.dto.MessageDtos.ReportNoticeVO;
import com.eldercare.message.service.ReportNoticeService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/message/notices")
@RequireRole({Role.ELDER, Role.FAMILY, Role.DOCTOR})
public class ReportNoticeController {
    private final ReportNoticeService service;

    public ReportNoticeController(ReportNoticeService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<ReportNoticeVO>> list(@RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listMine(CurrentUserContext.get(), page, size));
    }

    @GetMapping("/unread-count")
    public ApiResponse<NoticeUnreadVO> unreadCount() {
        return ApiResponse.ok(service.unreadCount(CurrentUserContext.get()));
    }

    @PutMapping("/{id}/read")
    public ApiResponse<ReportNoticeVO> markRead(@PathVariable Long id) {
        return ApiResponse.ok(service.markRead(CurrentUserContext.get(), id));
    }
}