package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.health.dto.HealthDtos.ThresholdSaveRequest;
import com.eldercare.health.dto.HealthDtos.ThresholdVO;
import com.eldercare.health.service.ThresholdService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
@RequireRole(Role.DOCTOR)
public class HealthThresholdController {
    private final ThresholdService service;

    public HealthThresholdController(ThresholdService service) {
        this.service = service;
    }

    @GetMapping("/elders/{elderlyId}/thresholds")
    public ApiResponse<List<ThresholdVO>> list(@PathVariable Long elderlyId) {
        return ApiResponse.ok(service.list(CurrentUserContext.get(), elderlyId));
    }

    @PutMapping("/elders/{elderlyId}/thresholds/{indicatorType}")
    public ApiResponse<List<ThresholdVO>> save(@PathVariable Long elderlyId, @PathVariable String indicatorType,
                                               @RequestBody ThresholdSaveRequest request) {
        return ApiResponse.ok(service.save(CurrentUserContext.get(), elderlyId, indicatorType, request));
    }

    @DeleteMapping("/elders/{elderlyId}/thresholds/{indicatorType}")
    public ApiResponse<List<ThresholdVO>> restore(@PathVariable Long elderlyId, @PathVariable String indicatorType) {
        return ApiResponse.ok(service.restoreDefault(CurrentUserContext.get(), elderlyId, indicatorType));
    }
}