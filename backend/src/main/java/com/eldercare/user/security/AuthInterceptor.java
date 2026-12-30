package com.eldercare.user.security;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokenService;
    private final ObjectMapper objectMapper;

    public AuthInterceptor(TokenService tokenService, ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        CurrentUser user;
        try {
            user = tokenService.resolveAccess(token);
        } catch (BizException ex) {
            write(response, ex.getStatus(), ex.getMessage());
            return false;
        }
        String method = request.getMethod();
        String uri = request.getRequestURI();
        boolean allowedWhenMustChange = ("GET".equals(method) && "/api/user/auth/me".equals(uri))
                || ("PUT".equals(method) && "/api/user/password".equals(uri))
                || ("POST".equals(method) && "/api/user/auth/logout".equals(uri));
        if (user.mustChangePassword() && !allowedWhenMustChange) {
            write(response, 403, "首次登录请先修改密码");
            return false;
        }
        RequireRole required = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (required == null) {
            required = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (required != null && !Arrays.asList(required.value()).contains(user.role())) {
            write(response, 403, "无权访问");
            return false;
        }
        CurrentUserContext.set(user);
        request.setAttribute("accessToken", token);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        CurrentUserContext.clear();
    }

    private void write(HttpServletResponse response, int status, String message) throws Exception {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(status, message));
    }
}