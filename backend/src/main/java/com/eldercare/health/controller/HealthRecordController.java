package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.health.dto.HealthDtos.RecordSubmitRequest;
import com.eldercare.health.dto.HealthDtos.RecordVO;
import com.eldercare.health.service.HealthRecordService;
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
@RequestMapping("/api/health")
public class HealthRecordController {
    private final HealthRecordService service;

    public HealthRecordController(HealthRecordService service) {
        this.service = service;
    }

    @GetMapping("/elders/{elderlyId}/records")
    public ApiResponse<PageResult<RecordVO>> list(@PathVariable Long elderlyId,
                                                  @RequestParam(required = false) String indicatorType,
                                                  @RequestParam(required = false)
                                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                  @RequestParam(required = false)
                                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.pageVO(CurrentUserContext.get(), elderlyId, indicatorType,
                startDate, endDate, page, size));
    }

    @PostMapping("/elders/{elderlyId}/records")
    @RequireRole({Role.ELDER, Role.FAMILY, Role.DOCTOR})
    public ApiResponse<RecordVO> submit(@PathVariable Long elderlyId, @RequestBody RecordSubmitRequest request) {
        return ApiResponse.ok(service.submit(CurrentUserContext.get(), elderlyId, request));
    }

    @PostMapping("/records/{recordId}/verify")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<RecordVO> verify(@PathVariable Long recordId) {
        return ApiResponse.ok(service.verify(CurrentUserContext.get(), recordId));
    }
}