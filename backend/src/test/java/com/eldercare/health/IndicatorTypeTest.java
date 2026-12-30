package com.eldercare.health;

import com.eldercare.common.BizException;
import com.eldercare.health.enums.IndicatorType;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertThrows;

class IndicatorTypeTest {
    @ParameterizedTest
    @CsvSource({"BLOOD_GLUCOSE,1,35,5.55", "HEART_RATE,30,220,72.5",
            "WEIGHT,2,300,65.25", "SPO2,50,100,98.5"})
    void checksRangeAndPrecision(IndicatorType type, BigDecimal lower, BigDecimal upper, BigDecimal invalid) {
        type.validateValue(lower);
        type.validateValue(upper);
        assertThrows(BizException.class, () -> type.validateValue(lower.subtract(BigDecimal.ONE)));
        assertThrows(BizException.class, () -> type.validateValue(upper.add(BigDecimal.ONE)));
        assertThrows(BizException.class, () -> type.validateValue(invalid));
    }
}
