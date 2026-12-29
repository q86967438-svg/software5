package com.eldercare.message.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.message.dto.MessageDtos.AnnouncementRequest;
import com.eldercare.message.dto.MessageDtos.AnnouncementSummaryVO;
import com.eldercare.message.dto.MessageDtos.AnnouncementVO;
import com.eldercare.message.service.AnnouncementService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/message")
public class AnnouncementController {
    private final AnnouncementService service;

    public AnnouncementController(AnnouncementService service) {
        this.service = service;
    }

    @GetMapping("/announcements")
    public ApiResponse<PageResult<AnnouncementSummaryVO>> list(@RequestParam(required = false) String category,
                                                               @RequestParam(required = false) String keyword,
                                                               @RequestParam(defaultValue = "1") int page,
                                                               @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listPublished(category, keyword, page, size));
    }

    @GetMapping("/announcements/{id}")
    public ApiResponse<AnnouncementVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(CurrentUserContext.get(), id));
    }

    @GetMapping("/admin/announcements")
    @RequireRole(Role.ADMIN)
    public ApiResponse<PageResult<AnnouncementSummaryVO>> adminList(@RequestParam(required = false) String status,
                                                                    @RequestParam(required = false) String category,
                                                                    @RequestParam(required = false) String keyword,
                                                                    @RequestParam(defaultValue = "1") int page,
                                                                    @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.adminList(status, category, keyword, page, size));
    }

    @PostMapping("/admin/announcements")
    @RequireRole(Role.ADMIN)
    public ApiResponse<AnnouncementVO> create(@RequestBody AnnouncementRequest request) {
        return ApiResponse.ok(service.create(CurrentUserContext.get(), request));
    }

    @PutMapping("/admin/announcements/{id}")
    @RequireRole(Role.ADMIN)
    public ApiResponse<AnnouncementVO> update(@PathVariable Long id, @RequestBody AnnouncementRequest request) {
        return ApiResponse.ok(service.update(CurrentUserContext.get(), id, request));
    }

    @PostMapping("/admin/announcements/{id}/publish")
    @RequireRole(Role.ADMIN)
    public ApiResponse<AnnouncementVO> publish(@PathVariable Long id) {
        return ApiResponse.ok(service.publish(CurrentUserContext.get(), id));
    }

    @DeleteMapping("/admin/announcements/{id}")
    @RequireRole(Role.ADMIN)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(CurrentUserContext.get(), id);
        return ApiResponse.ok(null);
    }
}