package com.eldercare.user.service;

import com.eldercare.common.BizException;

public final class Validation {
    private Validation() {
    }

    public static String requireText(String value, String label, int max) {
        if (value == null || value.trim().isEmpty()) {
            throw BizException.badRequest(label + "不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw BizException.badRequest(label + "长度不能超过" + max + "个字符");
        }
        return trimmed;
    }

    public static String requirePhone(String phone) {
        if (phone == null || !phone.trim().matches("^1\\d{10}$")) {
            throw BizException.badRequest("请输入11位手机号");
        }
        return phone.trim();
    }

    public static String requirePassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 32) {
            throw BizException.badRequest("密码长度须为6～32位");
        }
        return password;
    }

    public static String requireUsername(String username) {
        if (username == null || !username.trim().matches("^[A-Za-z0-9_]{3,32}$")) {
            throw BizException.badRequest("用户名须为3～32位字母、数字或下划线");
        }
        return username.trim();
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}