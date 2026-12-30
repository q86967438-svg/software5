package com.eldercare.user.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.user.dto.UserDtos.CurrentUserVO;
import com.eldercare.user.dto.UserDtos.PasswordChangeRequest;
import com.eldercare.user.dto.UserDtos.ProfileUpdateRequest;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.service.AuthService;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
public class ProfileController {
    private final AuthService authService;

    public ProfileController(AuthService authService) {
        this.authService = authService;
    }

    @PutMapping("/profile")
    public ApiResponse<CurrentUserVO> updateProfile(@RequestBody ProfileUpdateRequest request) {
        return ApiResponse.ok(authService.updateProfile(CurrentUserContext.get(), request));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@RequestBody PasswordChangeRequest request) {
        authService.changePassword(CurrentUserContext.get(), request);
        return ApiResponse.ok(null);
    }
}