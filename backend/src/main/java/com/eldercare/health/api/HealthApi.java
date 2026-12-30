package com.eldercare.health.api;

import com.eldercare.health.enums.IndicatorType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class HealthApi {
    private HealthApi() {
    }

    public enum Granularity {
        DAY, WEEK
    }

    public record RecordFilter(Long elderlyId, List<IndicatorType> indicatorTypes,
                               LocalDate startDate, LocalDate endDate) {
    }

    public record RecordQuery(Long elderlyId, List<IndicatorType> indicatorTypes,
                              LocalDate startDate, LocalDate endDate, int page, int size) {
    }

    public record RecordDTO(Long recordId, Long elderlyId, IndicatorType indicatorType, Integer systolic,
                            Integer diastolic, BigDecimal valueNum, String unit, LocalDateTime measuredAt,
                            String source, boolean isAbnormal, String abnormalComponents, boolean verified,
                            List<String> abnormalDetails) {
    }

    public record ThresholdRule(String component, BigDecimal lowerLimit, BigDecimal upperLimit) {
    }

    public record AggDTO(String bucket, IndicatorType indicatorType, String component, long count,
                         BigDecimal avg, BigDecimal max, BigDecimal min, long abnormalCount) {
    }
}
