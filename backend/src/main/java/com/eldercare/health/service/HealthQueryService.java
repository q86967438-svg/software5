package com.eldercare.health.service;

import com.eldercare.common.PageResult;
import com.eldercare.health.api.HealthApi.AggDTO;
import com.eldercare.health.api.HealthApi.Granularity;
import com.eldercare.health.api.HealthApi.RecordDTO;
import com.eldercare.health.api.HealthApi.RecordFilter;
import com.eldercare.health.api.HealthApi.RecordQuery;
import com.eldercare.health.api.HealthApi.ThresholdRule;
import com.eldercare.health.enums.IndicatorType;
import java.util.List;

public interface HealthQueryService {
    List<RecordDTO> readAll(RecordFilter filter);

    List<AggDTO> aggregate(RecordFilter filter, Granularity granularity);

    PageResult<RecordDTO> page(RecordQuery query);

    List<ThresholdRule> currentThresholds(Long elderlyId, IndicatorType indicatorType);
}