package com.eldercare.analysis;

import com.eldercare.analysis.service.AnalysisQueryService;
import com.eldercare.health.api.HealthApi.RecordDTO;
import com.eldercare.health.enums.IndicatorType;
import com.eldercare.health.service.HealthQueryService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.service.AccessService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnalysisQueryServiceTest {
    private final HealthQueryService health = mock(HealthQueryService.class);
    private final AccessService access = mock(AccessService.class);
    private final AnalysisQueryService service = new AnalysisQueryService(health, access);
    private final CurrentUser doctor = new CurrentUser(1L, "doctor", "Doctor", Role.DOCTOR, false);
    private final LocalDate start = LocalDate.of(2026, 1, 1);

    private RecordDTO point(long id, LocalDate day, String value) {
        return new RecordDTO(id, 2L, IndicatorType.BLOOD_GLUCOSE, null, null,
                new BigDecimal(value), "mmol/L", day.atTime(12, 0), "DOCTOR", false, null, true, List.of());
    }

    @Test
    void comparesUnroundedMeansAcrossAllPagesAndClipsPartialWeeks() {
        when(access.userExists(2L)).thenReturn(true);
        when(health.readAll(any())).thenReturn(List.of(point(1, start, "5.0"),
                point(2, start.plusDays(1), "5.1"))).thenReturn(List.of(point(3, start.minusDays(1), "5.0")));
        var result = service.analyze(doctor, 2L, start, start.plusDays(1), null,
                List.of("BLOOD_GLUCOSE"), "WEEK", 1, 1);
        assertEquals(1, result.detail().items().size());
        assertEquals(2, result.detail().total());
        assertEquals(new BigDecimal("1.0"), result.statistics().get(0).changeRate());
        var week = result.trends().get(0).points().get(0);
        assertEquals(start, week.bucketStart());
        assertEquals(start.plusDays(1), week.bucketEnd());
    }

    @Test
    void keepsSameCalendarDayInDifferentYearsDistinct() {
        when(access.userExists(2L)).thenReturn(true);
        when(health.readAll(any())).thenReturn(List.of(point(1, start, "5.0"),
                point(2, start.plusYears(1), "5.1"))).thenReturn(List.of());
        var result = service.analyze(doctor, 2L, start, start.plusYears(1), null,
                List.of("BLOOD_GLUCOSE"), "DAY", Integer.MAX_VALUE, 100);
        var points = result.trends().get(0).points();
        assertNotEquals(points.get(0).label(), points.get(1).label());
        assertNull(result.statistics().get(0).changeRate());
        assertTrue(result.detail().items().isEmpty());
    }
}
