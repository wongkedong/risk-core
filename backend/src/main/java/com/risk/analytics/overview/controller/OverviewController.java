package com.risk.analytics.overview.controller;

import com.risk.analytics.overview.dto.OverviewSnapshotDto;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.common.Result;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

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

    @GetMapping("/summary")
    public Result<OverviewSnapshotDto> getSummary(
            @RequestParam("portId") String portId,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate,
            @RequestParam(value = "templateId", required = false) Long templateId) {
        return Result.ok(overviewService.getSummary(portId, bizDate, templateId));
    }

    @GetMapping("/trends")
    public Result<OverviewTrendDto> getTrends(
            @RequestParam("portId") String portId,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId) {
        return Result.ok(overviewService.getTrends(portId, startDate, endDate, templateId));
    }
}
