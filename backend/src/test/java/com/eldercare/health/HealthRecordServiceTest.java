package com.eldercare.health;

import com.eldercare.health.dto.HealthDtos.RecordSubmitRequest;
import com.eldercare.health.entity.HealthRecord;
import com.eldercare.health.entity.HealthThreshold;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.mapper.HealthAlertMapper;
import com.eldercare.health.mapper.HealthDeviceMapper;
import com.eldercare.health.mapper.HealthRecordMapper;
import com.eldercare.health.service.HealthProfileService;
import com.eldercare.health.service.HealthRecordService;
import com.eldercare.health.service.ThresholdService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HealthRecordServiceTest {
    @Test
    void preservesDirectionAcrossThresholdChangesAndDoesNotGuessLegacyValues() {
        var records = mock(HealthRecordMapper.class);
        var thresholds = mock(ThresholdService.class);
        var access = mock(AccessService.class);
        when(access.userExists(3L)).thenReturn(true);
        var service = new HealthRecordService(records, mock(HealthAlertMapper.class), mock(HealthDeviceMapper.class),
                mock(HealthProfileService.class), thresholds, access);
        var rule = new HealthThreshold();
        rule.setComponent("SINGLE");
        rule.setLowerLimit(BigDecimal.valueOf(60));
        rule.setUpperLimit(BigDecimal.valueOf(100));
        when(thresholds.effectiveEntities(3L, IndicatorType.HEART_RATE)).thenReturn(List.of(rule));
        var request = new RecordSubmitRequest("HEART_RATE", null, null, BigDecimal.valueOf(55), "2026-01-01T10:00:00");
        var elder = new CurrentUser(3L, "demo", "演示", Role.ELDER, false);
        var saved = service.submit(elder, 3L, request);
        assertTrue(saved.abnormalDetails().get(0).contains("偏低"));
        var captured = ArgumentCaptor.forClass(HealthRecord.class);
        verify(records).insert(captured.capture());
        var history = captured.getValue();
        rule.setLowerLimit(BigDecimal.valueOf(50));
        assertEquals(saved.abnormalDetails(), service.toVO(history).abnormalDetails());
        history.setAbnormalDetails(null);
        assertTrue(service.toVO(history).abnormalDetails().get(0).contains("未保存"));
        assertFalse(service.submit(elder, 3L, request).isAbnormal());
    }
}
