package com.eldercare.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handle(Exception ex) {
        int status = ex instanceof ErrorResponse error ? error.getStatusCode().value() : 500;
        if (status >= 500) {
            log.error("Request failed: {}", ex.getClass().getName());
        }
        String message = switch (status) {
            case 400 -> "请检查输入内容";
            case 401 -> "请先登录";
            case 403 -> "无权访问";
            case 404 -> "资源不存在";
            case 405 -> "请求方法不支持";
            default -> status >= 500 ? "服务暂时不可用" : "请求未完成";
        };
        return ResponseEntity.status(status).body(ApiResponse.error(status, message));
    }
}
