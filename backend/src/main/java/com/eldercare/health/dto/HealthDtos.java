package com.eldercare.health.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class HealthDtos {
    private HealthDtos() {
    }

    public record ProfileUpdateRequest(String gender, LocalDate birthDate, String medicalHistory, String allergy,
                                       String emergencyContactName, String emergencyContactPhone, Integer version) {
    }

    public record ProfileVO(Long elderlyId, String elderlyName, String gender, LocalDate birthDate,
                            String medicalHistory, String allergy, String emergencyContactName,
                            String emergencyContactPhone, Long updatedBy, int version,
                            LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record RecordSubmitRequest(String indicatorType, Integer systolic, Integer diastolic,
                                      BigDecimal valueNum, String measuredAt) {
    }

    public record RecordVO(Long id, Long recordId, Long elderlyId, String indicatorType, String indicatorName,
                           Integer systolic, Integer diastolic, BigDecimal valueNum, String unit,
                           LocalDateTime measuredAt, String source, Long recorderId, String recorderName, String deviceId,
                           boolean isAbnormal, List<String> abnormalComponents, List<String> abnormalDetails,
                           boolean verified, Long verifiedBy, LocalDateTime verifiedAt,
                           Long alertId, String alertStatus, LocalDateTime createdAt) {
    }

    public record DeviceReportRequest(String deviceId, String deviceToken, Long elderlyId, String indicatorType,
                                      Integer systolic, Integer diastolic, BigDecimal valueNum, String measuredAt) {
    }

    public record DeviceResultVO(Long recordId, boolean duplicate, boolean isAbnormal,
                                 List<String> abnormalComponents, Long alertId, String alertStatus) {
    }

    public record ThresholdItemRequest(String component, BigDecimal lowerLimit, BigDecimal upperLimit) {
    }

    public record ThresholdSaveRequest(List<ThresholdItemRequest> items) {
    }

    public record ThresholdVO(Long id, String indicatorType, String component, BigDecimal lowerLimit,
                              BigDecimal upperLimit, boolean isDefault, Long updatedBy, LocalDateTime updatedAt) {
    }

    public record AlertActionRequest(String note) {
    }

    public record AlertSummaryVO(Long id, Long recordId, Long elderlyId, String elderlyName,
                                 String indicatorType, String indicatorName, List<String> abnormalComponents,
                                 String status, String handleNote, LocalDateTime viewedAt, Long handledBy,
                                 String handledByName, LocalDateTime handledAt, LocalDateTime createdAt) {
    }

    public record AlertDetailVO(AlertSummaryVO alert, RecordVO record) {
    }

    public record WorkbenchElderVO(Long elderlyId, String elderlyName, long pendingAlertCount) {
    }

    public record WorkbenchVO(List<WorkbenchElderVO> elders, long pendingAlertCount, long totalElders) {
    }
}
