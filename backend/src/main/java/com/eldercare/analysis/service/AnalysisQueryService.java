package com.eldercare.analysis.service;

import com.eldercare.analysis.dto.AnalysisDtos.AbnormalDistributionVO;
import com.eldercare.analysis.dto.AnalysisDtos.AnalysisPeriodVO;
import com.eldercare.analysis.dto.AnalysisDtos.AnalysisResultVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportSnapshot;
import com.eldercare.analysis.dto.AnalysisDtos.StatVO;
import com.eldercare.analysis.dto.AnalysisDtos.ThresholdSnapshotVO;
import com.eldercare.analysis.dto.AnalysisDtos.TrendPointVO;
import com.eldercare.analysis.dto.AnalysisDtos.TrendSeriesVO;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.health.api.HealthApi.Granularity;
import com.eldercare.health.api.HealthApi.RecordDTO;
import com.eldercare.health.api.HealthApi.RecordFilter;
import com.eldercare.health.api.HealthApi.ThresholdRule;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.enums.ThresholdComponent;
import com.eldercare.health.service.HealthQueryService;
import com.eldercare.user.enums.AccessOp;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

@Service
public class AnalysisQueryService {
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd");

    private final HealthQueryService healthQueryService;
    private final AccessService accessService;

    public AnalysisQueryService(HealthQueryService healthQueryService, AccessService accessService) {
        this.healthQueryService = healthQueryService;
        this.accessService = accessService;
    }

    public AnalysisResultVO analyze(CurrentUser user, Long elderlyId, LocalDate startDate, LocalDate endDate,
                                    Integer period, List<String> indicatorTypesRaw, String granularityRaw,
                                    int page, int size) {
        requireDoctorElder(user, elderlyId);
        LocalDate[] range = resolveRange(startDate, endDate, period);
        List<IndicatorType> types = parseIndicators(indicatorTypesRaw);
        Granularity granularity = parseGranularity(granularityRaw);
        Computation c = compute(elderlyId, range[0], range[1], types, granularity);
        int p = Math.max(page, 1);
        int s = size <= 0 ? 10 : Math.min(size, 100);
        List<RecordDTO> desc = new ArrayList<>(c.currentRecords);
        desc.sort((a, b) -> {
            int t = b.measuredAt().compareTo(a.measuredAt());
            return t != 0 ? t : Long.compare(b.recordId(), a.recordId());
        });
        PageResult<RecordDTO> detail = new PageResult<>(PageResult.slice(desc, p, s), desc.size(), p, s);
        return new AnalysisResultVO(c.period, c.statistics, c.trends, c.distribution, c.abnormalRecords,
                detail, c.thresholds);
    }

    public ReportSnapshot buildSnapshot(Long elderlyId, LocalDate startDate, LocalDate endDate,
                                        List<IndicatorType> types) {
        Computation c = compute(elderlyId, startDate, endDate, types, Granularity.DAY);
        return new ReportSnapshot(c.period, c.statistics, c.trends, c.distribution, c.abnormalRecords,
                c.thresholds, TimeUtil.now().toString());
    }

    private Computation compute(Long elderlyId, LocalDate startDate, LocalDate endDate,
                                List<IndicatorType> types, Granularity granularity) {
        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        LocalDate prevEnd = startDate.minusDays(1);
        LocalDate prevStart = prevEnd.minusDays(days - 1);
        AnalysisPeriodVO period = new AnalysisPeriodVO(startDate, endDate, prevStart, prevEnd, granularity.name());
        List<RecordDTO> current = healthQueryService.readAll(new RecordFilter(elderlyId, types, startDate, endDate));
        List<RecordDTO> previous = healthQueryService.readAll(new RecordFilter(elderlyId, types, prevStart, prevEnd));
        List<StatVO> statistics = new ArrayList<>();
        List<TrendSeriesVO> trends = new ArrayList<>();
        List<AbnormalDistributionVO> distribution = new ArrayList<>();
        List<ThresholdSnapshotVO> thresholds = new ArrayList<>();
        Map<IndicatorType, List<ThresholdRule>> byType = healthQueryService.thresholdsFor(elderlyId, types);
        for (IndicatorType type : types) {
            List<RecordDTO> typeCurrent = current.stream().filter(r -> r.indicatorType() == type).toList();
            List<RecordDTO> typePrevious = previous.stream().filter(r -> r.indicatorType() == type).toList();
            for (ThresholdComponent component : type.components()) {
                List<Val> vals = extractValues(typeCurrent, type, component);
                List<Val> prevVals = extractValues(typePrevious, type, component);
                StatVO stat = buildStat(type, component, vals, prevVals);
                statistics.add(stat);
                trends.add(buildTrend(type, component, vals, granularity, startDate, endDate));
                distribution.add(buildDistribution(type, component, vals));
            }
            List<ThresholdRule> rules = byType.getOrDefault(type, List.of());
            Map<String, ThresholdRule> ruleMap = new LinkedHashMap<>();
            for (ThresholdRule rule : rules) {
                ruleMap.put(rule.component(), rule);
            }
            for (ThresholdComponent component : type.components()) {
                ThresholdRule rule = ruleMap.get(component.name());
                if (rule != null) {
                    thresholds.add(new ThresholdSnapshotVO(type.name(), component.name(),
                            rule.lowerLimit(), rule.upperLimit()));
                }
            }
        }
        List<RecordDTO> abnormalRecords = new ArrayList<>(
                current.stream().filter(RecordDTO::isAbnormal).toList());
        abnormalRecords.sort((a, b) -> {
            int t = b.measuredAt().compareTo(a.measuredAt());
            return t != 0 ? t : Long.compare(b.recordId(), a.recordId());
        });
        return new Computation(period, current, statistics, trends, distribution, abnormalRecords, thresholds);
    }

    private List<Val> extractValues(List<RecordDTO> records, IndicatorType type, ThresholdComponent component) {
        List<Val> result = new ArrayList<>();
        for (RecordDTO r : records) {
            BigDecimal value;
            if (type == IndicatorType.BLOOD_PRESSURE) {
                if (component == ThresholdComponent.SYSTOLIC) {
                    value = r.systolic() == null ? null : BigDecimal.valueOf(r.systolic());
                } else if (component == ThresholdComponent.DIASTOLIC) {
                    value = r.diastolic() == null ? null : BigDecimal.valueOf(r.diastolic());
                } else {
                    value = null;
                }
            } else {
                value = component == ThresholdComponent.SINGLE ? r.valueNum() : null;
            }
            if (value == null) {
                continue;
            }
            boolean abnormal = isComponentAbnormal(r, type, component);
            result.add(new Val(r, value, abnormal));
        }
        return result;
    }

    private boolean isComponentAbnormal(RecordDTO r, IndicatorType type, ThresholdComponent component) {
        if (!r.isAbnormal()) {
            return false;
        }
        if (type != IndicatorType.BLOOD_PRESSURE) {
            return true;
        }
        String raw = r.abnormalComponents();
        if (raw == null || raw.isBlank()) {
            return false;
        }
        return List.of(raw.split(",")).contains(component.name());
    }

    private StatVO buildStat(IndicatorType type, ThresholdComponent component, List<Val> vals, List<Val> prevVals) {
        long validCount = vals.size();
        boolean hasData = validCount > 0;
        BigDecimal avg = null;
        BigDecimal max = null;
        BigDecimal min = null;
        BigDecimal abnormalRate = null;
        BigDecimal sum = BigDecimal.ZERO;
        long abnormalCount = 0;
        long streak = 0;
        if (hasData) {
            Set<LocalDate> abnormalDates = new TreeSet<>();
            for (Val v : vals) {
                sum = sum.add(v.value);
                if (min == null || v.value.compareTo(min) < 0) {
                    min = v.value;
                }
                if (max == null || v.value.compareTo(max) > 0) {
                    max = v.value;
                }
                if (v.abnormal) {
                    abnormalCount++;
                    abnormalDates.add(v.record.measuredAt().toLocalDate());
                }
            }
            avg = sum.divide(BigDecimal.valueOf(validCount), 1, RoundingMode.HALF_UP);
            abnormalRate = BigDecimal.valueOf(abnormalCount)
                    .divide(BigDecimal.valueOf(validCount), 4, RoundingMode.HALF_UP);
            LocalDate prevDate = null;
            long run = 0;
            for (LocalDate date : abnormalDates) {
                if (prevDate != null && prevDate.plusDays(1).equals(date)) {
                    run++;
                } else {
                    run = 1;
                }
                streak = Math.max(streak, run);
                prevDate = date;
            }
        }
        boolean prevHasData = !prevVals.isEmpty();
        BigDecimal prevAvg = null;
        BigDecimal changeRate = null;
        if (prevHasData) {
            BigDecimal prevSum = BigDecimal.ZERO;
            for (Val v : prevVals) {
                prevSum = prevSum.add(v.value);
            }
            prevAvg = prevSum.divide(BigDecimal.valueOf(prevVals.size()), 1, RoundingMode.HALF_UP);
            // Compare the two means before rounding either one for display.
            if (hasData && prevSum.signum() != 0) {
                BigDecimal baseline = prevSum.multiply(BigDecimal.valueOf(validCount));
                changeRate = sum.multiply(BigDecimal.valueOf(prevVals.size()))
                        .subtract(baseline).movePointRight(2)
                        .divide(baseline, 1, RoundingMode.HALF_UP);
            }
        }
        return new StatVO(type.name(), type.displayName(), type.unit(), component.name(),
                component.displayName(), validCount, hasData, avg, max, min, abnormalCount, abnormalRate,
                changeRate, prevAvg, prevHasData, streak);
    }

    private TrendSeriesVO buildTrend(IndicatorType type, ThresholdComponent component, List<Val> vals,
                                     Granularity granularity, LocalDate periodStart, LocalDate periodEnd) {
        TreeMap<LocalDate, List<Val>> buckets = new TreeMap<>();
        for (Val v : vals) {
            LocalDate date = v.record.measuredAt().toLocalDate();
            LocalDate bucket = granularity == Granularity.WEEK
                    ? date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : date;
            buckets.computeIfAbsent(bucket, k -> new ArrayList<>()).add(v);
        }
        List<TrendPointVO> points = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Val>> entry : buckets.entrySet()) {
            LocalDate bucketStart = entry.getKey();
            LocalDate bucketEnd = granularity == Granularity.WEEK
                    ? bucketStart.plusDays(6) : bucketStart;
            if (bucketStart.isBefore(periodStart)) {
                bucketStart = periodStart;
            }
            if (bucketEnd.isAfter(periodEnd)) {
                bucketEnd = periodEnd;
            }
            BigDecimal sum = BigDecimal.ZERO;
            BigDecimal min = null;
            BigDecimal max = null;
            long abnormal = 0;
            for (Val v : entry.getValue()) {
                sum = sum.add(v.value);
                if (min == null || v.value.compareTo(min) < 0) {
                    min = v.value;
                }
                if (max == null || v.value.compareTo(max) > 0) {
                    max = v.value;
                }
                if (v.abnormal) {
                    abnormal++;
                }
            }
            BigDecimal avg = sum.divide(BigDecimal.valueOf(entry.getValue().size()), 1, RoundingMode.HALF_UP);
            DateTimeFormatter fmt = periodStart.getYear() == periodEnd.getYear()
                    ? MONTH_DAY : DateTimeFormatter.ISO_LOCAL_DATE;
            String label = granularity == Granularity.WEEK
                    ? bucketStart.format(fmt) + "~" + bucketEnd.format(fmt)
                    : bucketStart.format(fmt);
            points.add(new TrendPointVO(bucketStart, bucketEnd, label, entry.getValue().size(), avg, max, min,
                    abnormal));
        }
        return new TrendSeriesVO(type.name(), type.displayName(), type.unit(), component.name(),
                component.displayName(), points);
    }

    private AbnormalDistributionVO buildDistribution(IndicatorType type, ThresholdComponent component,
                                                     List<Val> vals) {
        long morning = 0;
        long noon = 0;
        long evening = 0;
        for (Val v : vals) {
            if (!v.abnormal) {
                continue;
            }
            int hour = v.record.measuredAt().getHour();
            if (hour >= 6 && hour <= 11) {
                morning++;
            } else if (hour >= 12 && hour <= 17) {
                noon++;
            } else {
                evening++;
            }
        }
        return new AbnormalDistributionVO(type.name(), type.displayName(), component.name(),
                component.displayName(), morning, noon, evening, morning + noon + evening);
    }

    private void requireDoctorElder(CurrentUser user, Long elderlyId) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() != Role.DOCTOR) {
            throw BizException.forbidden("仅负责医生可查看趋势分析");
        }
        if (elderlyId == null) {
            throw BizException.badRequest("请选择老人");
        }
        if (!accessService.userExists(elderlyId)) {
            throw BizException.notFound("老人不存在");
        }
        accessService.assertAccess(user, elderlyId, AccessOp.MANAGE);
    }

    private LocalDate[] resolveRange(LocalDate startDate, LocalDate endDate, Integer period) {
        if (startDate != null || endDate != null) {
            if (startDate == null || endDate == null) {
                throw BizException.badRequest("开始日期和结束日期须同时填写");
            }
            if (startDate.isAfter(endDate)) {
                throw BizException.badRequest("开始日期不能晚于结束日期");
            }
            if (ChronoUnit.DAYS.between(startDate, endDate) > 1825) {
                throw BizException.badRequest("统计时段过长");
            }
            return new LocalDate[]{startDate, endDate};
        }
        int p = period == null ? 30 : period;
        if (p != 7 && p != 30 && p != 90) {
            throw BizException.badRequest("统计周期仅支持7、30或90天");
        }
        LocalDate end = LocalDate.now(TimeUtil.ZONE);
        return new LocalDate[]{end.minusDays(p - 1L), end};
    }

    private List<IndicatorType> parseIndicators(List<String> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return List.of(IndicatorType.values());
        }
        Set<IndicatorType> set = new LinkedHashSet<>();
        for (String raw : rawList) {
            if (raw == null) {
                continue;
            }
            for (String part : raw.split(",")) {
                if (!part.isBlank()) {
                    set.add(IndicatorType.parse(part));
                }
            }
        }
        if (set.isEmpty()) {
            return List.of(IndicatorType.values());
        }
        return new ArrayList<>(set);
    }

    public List<IndicatorType> parseIndicatorList(List<String> rawList) {
        return parseIndicators(rawList);
    }

    private Granularity parseGranularity(String raw) {
        if (raw == null || raw.isBlank()) {
            return Granularity.DAY;
        }
        try {
            return Granularity.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("聚合粒度仅支持DAY或WEEK");
        }
    }

    private record Val(RecordDTO record, BigDecimal value, boolean abnormal) {
    }

    private static final class Computation {
        private final AnalysisPeriodVO period;
        private final List<RecordDTO> currentRecords;
        private final List<StatVO> statistics;
        private final List<TrendSeriesVO> trends;
        private final List<AbnormalDistributionVO> distribution;
        private final List<RecordDTO> abnormalRecords;
        private final List<ThresholdSnapshotVO> thresholds;

        private Computation(AnalysisPeriodVO period, List<RecordDTO> currentRecords, List<StatVO> statistics,
                            List<TrendSeriesVO> trends, List<AbnormalDistributionVO> distribution,
                            List<RecordDTO> abnormalRecords, List<ThresholdSnapshotVO> thresholds) {
            this.period = period;
            this.currentRecords = currentRecords;
            this.statistics = statistics;
            this.trends = trends;
            this.distribution = distribution;
            this.abnormalRecords = abnormalRecords;
            this.thresholds = thresholds;
        }
    }
}
