package com.eldercare.analysis.controller;

import com.eldercare.analysis.dto.AnalysisDtos.AnalysisResultVO;
import com.eldercare.analysis.dto.AnalysisDtos.CandidateVO;
import com.eldercare.analysis.dto.AnalysisDtos.PushRecordVO;
import com.eldercare.analysis.dto.AnalysisDtos.PushResultVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportCreateRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportDetailVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportPublishRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportPushRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportRetryRequest;
import com.eldercare.analysis.dto.AnalysisDtos.ReportSummaryVO;
import com.eldercare.analysis.dto.AnalysisDtos.ReportUpdateRequest;
import com.eldercare.analysis.service.AnalysisQueryService;
import com.eldercare.analysis.service.ReportService;
import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {
    private final AnalysisQueryService analysisQueryService;
    private final ReportService reportService;

    public AnalysisController(AnalysisQueryService analysisQueryService, ReportService reportService) {
        this.analysisQueryService = analysisQueryService;
        this.reportService = reportService;
    }

    @GetMapping("/trends")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<AnalysisResultVO> trends(@RequestParam Long elderlyId,
                                                @RequestParam(required = false)
                                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                @RequestParam(required = false)
                                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                @RequestParam(required = false) Integer period,
                                                @RequestParam(required = false) List<String> indicatorTypes,
                                                @RequestParam(required = false) String granularity,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(analysisQueryService.analyze(CurrentUserContext.get(), elderlyId, startDate,
                endDate, period, indicatorTypes, granularity, page, size));
    }

    @GetMapping("/statistics")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<AnalysisResultVO> statistics(@RequestParam Long elderlyId,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                    @RequestParam(required = false) Integer period,
                                                    @RequestParam(required = false) List<String> indicatorTypes,
                                                    @RequestParam(required = false) String granularity,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(analysisQueryService.analyze(CurrentUserContext.get(), elderlyId, startDate,
                endDate, period, indicatorTypes, granularity, page, size));
    }

    @PostMapping("/reports")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<ReportDetailVO> createReport(@RequestBody ReportCreateRequest request) {
        return ApiResponse.ok(reportService.create(CurrentUserContext.get(), request));
    }

    @GetMapping("/reports")
    public ApiResponse<PageResult<ReportSummaryVO>> listReports(@RequestParam(required = false) Long elderlyId,
                                                                @RequestParam(defaultValue = "1") int page,
                                                                @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(reportService.list(CurrentUserContext.get(), elderlyId, page, size));
    }

    @GetMapping("/reports/{id}")
    public ApiResponse<ReportDetailVO> reportDetail(@PathVariable Long id) {
        return ApiResponse.ok(reportService.detail(CurrentUserContext.get(), id));
    }

    @PutMapping("/reports/{id}")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<ReportDetailVO> updateReport(@PathVariable Long id,
                                                    @RequestBody ReportUpdateRequest request) {
        return ApiResponse.ok(reportService.updateDraft(CurrentUserContext.get(), id, request));
    }

    @PostMapping("/reports/{id}/publish")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<ReportDetailVO> publishReport(@PathVariable Long id,
                                                     @RequestBody(required = false) ReportPublishRequest request) {
        return ApiResponse.ok(reportService.publish(CurrentUserContext.get(), id, request));
    }

    @PostMapping("/reports/{id}/push")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<PushResultVO> pushReport(@PathVariable Long id,
                                                @RequestBody ReportPushRequest request) {
        return ApiResponse.ok(reportService.push(CurrentUserContext.get(), id, request));
    }

    @PostMapping("/reports/{id}/retry")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<PushResultVO> retryPush(@PathVariable Long id,
                                               @RequestBody(required = false) ReportRetryRequest request) {
        return ApiResponse.ok(reportService.retry(CurrentUserContext.get(), id, request));
    }

    @GetMapping("/reports/{id}/pushes")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<List<PushRecordVO>> pushes(@PathVariable Long id) {
        return ApiResponse.ok(reportService.listPushes(CurrentUserContext.get(), id));
    }

    @GetMapping("/elders/{elderlyId}/report-candidates")
    @RequireRole(Role.DOCTOR)
    public ApiResponse<List<CandidateVO>> candidates(@PathVariable Long elderlyId) {
        return ApiResponse.ok(reportService.candidates(CurrentUserContext.get(), elderlyId));
    }
}
