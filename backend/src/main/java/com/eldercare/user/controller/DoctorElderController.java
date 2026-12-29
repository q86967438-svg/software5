package com.eldercare.user.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.user.dto.UserDtos.DoctorElderVO;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import com.eldercare.user.service.RelationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/doctor/elders")
@RequireRole(Role.DOCTOR)
public class DoctorElderController {
    private final RelationService service;

    public DoctorElderController(RelationService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<DoctorElderVO>> list(@RequestParam(required = false) String keyword,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listEldersOfDoctor(CurrentUserContext.get().id(), keyword, page, size));
    }
}