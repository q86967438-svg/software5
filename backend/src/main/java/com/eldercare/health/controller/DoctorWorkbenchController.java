package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.health.controller.HealthAlertController;
import com.eldercare.health.dto.HealthDtos.WorkbenchVO;
import com.eldercare.health.service.AlertService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health/doctor/workbench")
@RequireRole(Role.DOCTOR)
public class DoctorWorkbenchController {
    private final AlertService service;

    public DoctorWorkbenchController(AlertService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<WorkbenchVO> workbench() {
        return ApiResponse.ok(service.workbench(CurrentUserContext.get()));
    }
}