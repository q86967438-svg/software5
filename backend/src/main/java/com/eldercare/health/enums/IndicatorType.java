package com.eldercare.health.enums;

import com.eldercare.common.BizException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public enum IndicatorType {
    BLOOD_PRESSURE("血压", "mmHg", 0),
    BLOOD_GLUCOSE("血糖", "mmol/L", 1),
    HEART_RATE("心率", "次/分", 0),
    WEIGHT("体重", "kg", 1),
    SPO2("血氧", "%", 0);

    private final String displayName;
    private final String unit;
    private final int scale;

    IndicatorType(String displayName, String unit, int scale) {
        this.displayName = displayName;
        this.unit = unit;
        this.scale = scale;
    }

    public String displayName() {
        return displayName;
    }

    public String unit() {
        return unit;
    }

    public int scale() {
        return scale;
    }

    public List<ThresholdComponent> components() {
        return this == BLOOD_PRESSURE
                ? List.of(ThresholdComponent.SYSTOLIC, ThresholdComponent.DIASTOLIC)
                : List.of(ThresholdComponent.SINGLE);
    }

    public static IndicatorType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.badRequest("请选择指标类型");
        }
        try {
            return IndicatorType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("不支持的指标类型");
        }
    }

    public static IndicatorType tryParse(String raw) {
        try {
            return parse(raw);
        } catch (BizException ex) {
            return null;
        }
    }

    public void validateValue(BigDecimal value) {
        if (value == null) {
            throw BizException.badRequest("请输入指标数值");
        }
        if (this == BLOOD_PRESSURE) {
            throw BizException.badRequest("血压需填写收缩压和舒张压");
        }
        BigDecimal min;
        BigDecimal max;
        switch (this) {
            case BLOOD_GLUCOSE -> {
                min = new BigDecimal("1.0");
                max = new BigDecimal("35.0");
            }
            case HEART_RATE -> {
                min = new BigDecimal("30");
                max = new BigDecimal("220");
            }
            case WEIGHT -> {
                min = new BigDecimal("2.0");
                max = new BigDecimal("300.0");
            }
            case SPO2 -> {
                min = new BigDecimal("50");
                max = new BigDecimal("100");
            }
            default -> throw BizException.badRequest("不支持的指标类型");
        }
        if (value.stripTrailingZeros().scale() > scale) {
            throw BizException.badRequest(scale == 0 ? "该指标数值必须为整数" : "该指标数值最多保留1位小数");
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw BizException.badRequest("指标数值超出合理范围");
        }
    }
}