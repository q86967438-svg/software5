package com.eldercare.health.enums;

import com.eldercare.common.BizException;
import java.util.Locale;

public enum AlertStatus {
    PENDING, VIEWED, HANDLED, IGNORED;

    public static AlertStatus parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.badRequest("预警状态不能为空");
        }
        try {
            return AlertStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("预警状态不合法");
        }
    }
}