package com.eldercare.user.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.user.dto.UserDtos.FamilyRelationVO;
import com.eldercare.user.dto.UserDtos.RelationBindRequest;
import com.eldercare.user.dto.UserDtos.RelationVO;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import com.eldercare.user.service.RelationService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/admin")
@RequireRole(Role.ADMIN)
public class RelationAdminController {
    private final RelationService service;

    public RelationAdminController(RelationService service) {
        this.service = service;
    }

    @GetMapping("/relations")
    public ApiResponse<PageResult<RelationVO>> listRelations(@RequestParam(required = false) Long doctorId,
                                                             @RequestParam(required = false) Long elderlyId,
                                                             @RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listDoctorRelations(doctorId, elderlyId, page, size));
    }

    @PostMapping("/relations")
    public ApiResponse<RelationVO> bind(@RequestBody RelationBindRequest request) {
        return ApiResponse.ok(service.bindDoctor(CurrentUserContext.get(), request));
    }

    @DeleteMapping("/relations")
    public ApiResponse<Void> unbind(@RequestParam Long doctorId, @RequestParam Long elderlyId) {
        service.unbindDoctor(CurrentUserContext.get(), doctorId, elderlyId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/family-relations")
    public ApiResponse<PageResult<FamilyRelationVO>> listFamilyRelations(@RequestParam(required = false) Long familyId,
                                                                         @RequestParam(required = false) Long elderlyId,
                                                                         @RequestParam(defaultValue = "1") int page,
                                                                         @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listFamilyRelations(familyId, elderlyId, page, size));
    }

    @PostMapping("/family-relations")
    public ApiResponse<FamilyRelationVO> bindFamily(@RequestBody RelationBindRequest request) {
        return ApiResponse.ok(service.bindFamily(CurrentUserContext.get(), request));
    }

    @DeleteMapping("/family-relations")
    public ApiResponse<Void> unbindFamily(@RequestParam Long familyId, @RequestParam Long elderlyId) {
        service.unbindFamily(CurrentUserContext.get(), familyId, elderlyId);
        return ApiResponse.ok(null);
    }
}
