package com.eldercare.analysis.dto;

import com.eldercare.common.PageResult;
import com.eldercare.health.api.HealthApi.RecordDTO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class AnalysisDtos {
    private AnalysisDtos() {
    }

    public record ReportCreateRequest(Long elderlyId, LocalDate periodStart, LocalDate periodEnd,
                                      List<String> indicatorTypes, Long correctsReportId) {
    }

    public record ReportUpdateRequest(String advice, Integer version) {
    }

    public record ReportPublishRequest(Integer version) {
    }

    public record ReportPushRequest(List<Long> receiverIds) {
    }

    public record ReportRetryRequest(List<Long> receiverIds) {
    }

    public record AnalysisPeriodVO(LocalDate startDate, LocalDate endDate, LocalDate previousStartDate,
                                   LocalDate previousEndDate, String granularity) {
    }

    public record StatVO(String indicatorType, String indicatorName, String unit, String component,
                         String componentName, long validCount, boolean hasData, BigDecimal avg,
                         BigDecimal max, BigDecimal min, long abnormalCount, BigDecimal abnormalRate,
                         BigDecimal changeRate, BigDecimal prevAvg, boolean prevHasData,
                         long longestAbnormalStreakDays) {
    }

    public record TrendPointVO(LocalDate bucketStart, LocalDate bucketEnd, String label, long count,
                               BigDecimal avg, BigDecimal max, BigDecimal min, long abnormalCount) {
    }

    public record TrendSeriesVO(String indicatorType, String indicatorName, String unit, String component,
                                String componentName, List<TrendPointVO> points) {
    }

    public record AbnormalDistributionVO(String indicatorType, String indicatorName, String component,
                                         String componentName, long morning, long noon, long evening,
                                         long total) {
    }

    public record ThresholdSnapshotVO(String indicatorType, String component, BigDecimal lowerLimit,
                                      BigDecimal upperLimit) {
    }

    public record ReportSnapshot(AnalysisPeriodVO period, List<StatVO> statistics,
                                 List<TrendSeriesVO> trends,
                                 List<AbnormalDistributionVO> abnormalDistribution,
                                 List<RecordDTO> abnormalRecords,
                                 List<ThresholdSnapshotVO> thresholds, String generatedAt) {
    }

    public record AnalysisResultVO(AnalysisPeriodVO period, List<StatVO> statistics,
                                   List<TrendSeriesVO> trends,
                                   List<AbnormalDistributionVO> abnormalDistribution,
                                   List<RecordDTO> abnormalRecords, PageResult<RecordDTO> detail,
                                   List<ThresholdSnapshotVO> thresholds) {
    }

    public record PushRecordVO(Long id, Long reportId, Long receiverId, String receiverName, String receiverRole,
                               String pushStatus, Long noticeId, String failReason, int attempts,
                               LocalDateTime attemptedAt, LocalDateTime sentAt, LocalDateTime reportReadAt) {
    }

    public record ReportSummaryVO(Long reportId, Long elderlyId, String elderlyName, Long doctorId,
                                  String doctorName, LocalDate periodStart, LocalDate periodEnd,
                                  String status, int version, Long correctsReportId,
                                  LocalDateTime publishedAt, LocalDateTime createdAt, LocalDateTime updatedAt,
                                  String pushStatus, Long noticeId, LocalDateTime reportReadAt) {
    }

    public record ReportDetailVO(Long reportId, Long elderlyId, String elderlyName, Long doctorId,
                                 String doctorName, LocalDate periodStart, LocalDate periodEnd,
                                 String status, int version, Long correctsReportId, String advice,
                                 String disclaimer, ReportSnapshot snapshot,
                                 List<ThresholdSnapshotVO> thresholds, LocalDateTime createdAt,
                                 LocalDateTime updatedAt, LocalDateTime publishedAt, LocalDateTime myReadAt,
                                 List<PushRecordVO> pushRecords) {
    }

    public record PushResultVO(List<PushRecordVO> items, int successCount, int failedCount) {
    }

    public record CandidateVO(Long id, String realName, String role) {
    }
}
