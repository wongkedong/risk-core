package com.risk.analytics.overview.controller;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.common.PageResult;
import com.risk.common.Result;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览模板驱动接口：/api/analytics/overview/**。
 */
@RestController
@RequestMapping("/api/analytics/overview")
public class OverviewController {

    private final OverviewService overviewService;

    public OverviewController(OverviewService overviewService) {
        this.overviewService = overviewService;
    }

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

    @GetMapping("/trends")
    public Result<OverviewTrendDto> getTrends(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId) {
        return Result.ok(overviewService.getTrends(portIds, startDate, endDate, templateId));
    }
}
