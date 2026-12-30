package com.eldercare.user.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.user.dto.UserDtos.CurrentUserVO;
import com.eldercare.user.dto.UserDtos.LoginRequest;
import com.eldercare.user.dto.UserDtos.LoginResultVO;
import com.eldercare.user.dto.UserDtos.RefreshRequest;
import com.eldercare.user.dto.UserDtos.RegisterRequest;
import com.eldercare.user.dto.UserDtos.UserVO;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.TokenService;
import com.eldercare.user.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/auth")
public class AuthController {
    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(AuthService authService, TokenService tokenService) {
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @PostMapping("/register")
    public ApiResponse<UserVO> register(@RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResultVO> login(@RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginResultVO> refresh(@RequestBody RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request == null ? null : request.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        Object token = request.getAttribute("accessToken");
        tokenService.revokeCurrent(token == null ? null : token.toString());
        CurrentUserContext.clear();
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<CurrentUserVO> me() {
        CurrentUser current = CurrentUserContext.get();
        return ApiResponse.ok(authService.me(current));
    }
}