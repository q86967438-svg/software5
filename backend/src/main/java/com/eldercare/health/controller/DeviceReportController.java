package com.eldercare.health.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.health.dto.HealthDtos.DeviceReportRequest;
import com.eldercare.health.dto.HealthDtos.DeviceResultVO;
import com.eldercare.health.service.HealthRecordService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health/device")
public class DeviceReportController {
    private final HealthRecordService service;

    public DeviceReportController(HealthRecordService service) {
        this.service = service;
    }

    @PostMapping("/reports")
    public ApiResponse<DeviceResultVO> report(@RequestBody DeviceReportRequest request) {
        return ApiResponse.ok(service.ingestDevice(request));
    }
}