package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.health.dto.HealthDtos.ProfileUpdateRequest;
import com.eldercare.health.dto.HealthDtos.ProfileVO;
import com.eldercare.health.service.HealthProfileService;
import com.eldercare.user.dto.UserBrief;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthProfileController {
    private final HealthProfileService service;

    public HealthProfileController(HealthProfileService service) {
        this.service = service;
    }

    @GetMapping("/elders/{elderlyId}/profile")
    public ApiResponse<ProfileVO> get(@PathVariable Long elderlyId) {
        return ApiResponse.ok(service.get(CurrentUserContext.get(), elderlyId));
    }

    @PutMapping("/elders/{elderlyId}/profile")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<ProfileVO> update(@PathVariable Long elderlyId, @RequestBody ProfileUpdateRequest request) {
        return ApiResponse.ok(service.update(CurrentUserContext.get(), elderlyId, request));
    }

    @GetMapping("/family/elders")
    @RequireRole(Role.FAMILY)
    public ApiResponse<List<UserBrief>> familyElders() {
        return ApiResponse.ok(service.familyElders(CurrentUserContext.get()));
    }
}