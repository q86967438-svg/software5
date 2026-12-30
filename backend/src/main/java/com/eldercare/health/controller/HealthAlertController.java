package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.health.dto.HealthDtos.AlertActionRequest;
import com.eldercare.health.dto.HealthDtos.AlertDetailVO;
import com.eldercare.health.dto.HealthDtos.AlertSummaryVO;
import com.eldercare.health.service.AlertService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health/alerts")
@RequireRole(Role.DOCTOR)
public class HealthAlertController {
    private final AlertService service;

    public HealthAlertController(AlertService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<AlertSummaryVO>> list(@RequestParam(required = false) Long elderlyId,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false)
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                        @RequestParam(required = false)
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                        @RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.list(CurrentUserContext.get(), elderlyId, status, startDate, endDate, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<AlertDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(CurrentUserContext.get(), id));
    }

    @PostMapping("/{id}/view")
    public ApiResponse<AlertDetailVO> view(@PathVariable Long id) {
        return ApiResponse.ok(service.markViewed(CurrentUserContext.get(), id));
    }

    @PostMapping("/{id}/handle")
    public ApiResponse<AlertDetailVO> handle(@PathVariable Long id, @RequestBody AlertActionRequest request) {
        return ApiResponse.ok(service.handle(CurrentUserContext.get(), id, request, false));
    }

    @PostMapping("/{id}/ignore")
    public ApiResponse<AlertDetailVO> ignore(@PathVariable Long id, @RequestBody AlertActionRequest request) {
        return ApiResponse.ok(service.handle(CurrentUserContext.get(), id, request, true));
    }
}