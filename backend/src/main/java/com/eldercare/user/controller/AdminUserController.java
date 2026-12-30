package com.eldercare.user.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.user.dto.UserDtos.AccountCreateRequest;
import com.eldercare.user.dto.UserDtos.AccountUpdateRequest;
import com.eldercare.user.dto.UserDtos.StatusResultVO;
import com.eldercare.user.dto.UserDtos.StatusUpdateRequest;
import com.eldercare.user.dto.UserDtos.UserVO;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import com.eldercare.user.service.UserAdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/admin/users")
@RequireRole(Role.ADMIN)
public class AdminUserController {
    private final UserAdminService service;

    public AdminUserController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<UserVO>> list(@RequestParam(required = false) String role,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.listUsers(role, keyword, status, page, size));
    }

    @PostMapping
    public ApiResponse<UserVO> create(@RequestBody AccountCreateRequest request) {
        return ApiResponse.ok(service.createUser(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<UserVO> update(@PathVariable Long id, @RequestBody AccountUpdateRequest request) {
        return ApiResponse.ok(service.updateUser(id, request));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<StatusResultVO> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateRequest request) {
        return ApiResponse.ok(service.updateStatus(CurrentUserContext.get(), id,
                request == null ? null : request.status(), Role.ELDER, Role.FAMILY));
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id) {
        service.resetPassword(id, Role.ELDER, Role.FAMILY);
        return ApiResponse.ok(null);
    }
}