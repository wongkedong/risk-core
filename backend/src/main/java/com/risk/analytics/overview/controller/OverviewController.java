package com.risk.analytics.overview.controller;

import com.risk.analytics.overview.dto.NavPointDto;
import com.risk.analytics.overview.dto.OverviewSummaryDto;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.common.Result;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览接口：/api/analytics/overview/**。
 */
@RestController
@RequestMapping("/api/analytics/overview")
public class OverviewController {

    private final OverviewService overviewService;

    public OverviewController(OverviewService overviewService) {
        this.overviewService = overviewService;
    }

    @GetMapping("/summary")
    public Result<OverviewSummaryDto> getSummary(
            @RequestParam("portId") String portId,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate) {
        return Result.ok(overviewService.getSummary(portId, bizDate));
    }

    @GetMapping("/nav-series")
    public Result<List<NavPointDto>> getNavSeries(
            @RequestParam("portId") String portId,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.ok(overviewService.getNavSeries(portId, startDate, endDate));
    }
}
