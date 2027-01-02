package com.risk.analytics.overview.controller;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.service.OverviewExportService;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.common.PageResult;
import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览模板驱动接口：/api/analytics/overview/**。
 */
@RestController
@RequestMapping("/api/analytics/overview")
public class OverviewController {

    private final OverviewService overviewService;
    private final OverviewExportService overviewExportService;

    @Autowired
    public OverviewController(OverviewService overviewService,
                              OverviewExportService overviewExportService) {
        this.overviewService = overviewService;
        this.overviewExportService = overviewExportService;
    }

    public OverviewController(OverviewService overviewService) {
        this(overviewService, null);
    }

    @AuditLog(category = AuditCategory.QUERY, action = "产品总览明细查询")
    @GetMapping("/records")
    public Result<PageResult<OverviewMetricRow>> getRecords(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(overviewService.getRecords(
                portIds, startDate, endDate, templateId, page, size));
    }

    @AuditLog(category = AuditCategory.QUERY, action = "产品总览趋势查询")
    @GetMapping("/trends")
    public Result<OverviewTrendDto> getTrends(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId) {
        return Result.ok(overviewService.getTrends(portIds, startDate, endDate, templateId));
    }

    @AuditLog(category = AuditCategory.EXPORT, action = "产品总览全量导出")
    @GetMapping("/export")
    public void exportOverview(
            HttpServletResponse response,
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId) throws IOException {
        overviewExportService.export(response, portIds, startDate, endDate, templateId);
    }
}
