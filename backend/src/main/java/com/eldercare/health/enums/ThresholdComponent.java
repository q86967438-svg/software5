package com.eldercare.health.enums;

import com.eldercare.common.BizException;
import java.util.Locale;

public enum ThresholdComponent {
    SYSTOLIC, DIASTOLIC, SINGLE;

    public static ThresholdComponent parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.badRequest("阈值分量不能为空");
        }
        try {
            return ThresholdComponent.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("阈值分量不合法");
        }
    }

    public String displayName() {
        return switch (this) {
            case SYSTOLIC -> "收缩压";
            case DIASTOLIC -> "舒张压";
            case SINGLE -> "单值";
        };
    }
}