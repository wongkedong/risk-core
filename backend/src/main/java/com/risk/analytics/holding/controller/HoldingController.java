package com.risk.analytics.holding.controller;

import com.risk.analytics.holding.dto.FullAssetMetricRow;
import com.risk.analytics.holding.dto.HoldingAllocationDto;
import com.risk.analytics.holding.dto.HoldingChangeDto;
import com.risk.analytics.holding.dto.HoldingChangeTradeRowDto;
import com.risk.analytics.holding.dto.HoldingDetailRowDto;
import com.risk.analytics.holding.dto.HoldingSeriesDto;
import com.risk.analytics.holding.service.HoldingChangeService;
import com.risk.analytics.holding.service.HoldingService;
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
 * 持仓分析接口：/api/analytics/holding/**（卡片 a 资产配置 + 卡片 b 全量资产）。
 */
@RestController
@RequestMapping("/api/analytics/holding")
public class HoldingController {

    private final HoldingService holdingService;
    private final HoldingChangeService holdingChangeService;

    public HoldingController(HoldingService holdingService, HoldingChangeService holdingChangeService) {
        this.holdingService = holdingService;
        this.holdingChangeService = holdingChangeService;
    }

    @GetMapping("/allocation")
    public Result<HoldingAllocationDto> getAllocation(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate,
            @RequestParam(value = "penetrationMode", defaultValue = "DIRECT") String penetrationMode,
            @RequestParam(value = "dimension", defaultValue = "SEC_TYPE") String dimension) {
        return Result.ok(holdingService.getAllocation(portIds, bizDate, penetrationMode, dimension));
    }

    @GetMapping("/allocation/details")
    public Result<PageResult<HoldingDetailRowDto>> getAllocationDetails(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate,
            @RequestParam(value = "penetrationMode", defaultValue = "DIRECT") String penetrationMode,
            @RequestParam(value = "dimension", defaultValue = "SEC_TYPE") String dimension,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(holdingService.getAllocationDetails(
                portIds, bizDate, penetrationMode, dimension, category, page, size));
    }

    @GetMapping("/full-assets")
    public Result<PageResult<FullAssetMetricRow>> getFullAssets(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "penetrationMode", defaultValue = "DIRECT") String penetrationMode,
            @RequestParam(value = "templateId", required = false) Long templateId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(holdingService.getFullAssets(
                portIds, startDate, endDate, penetrationMode, templateId, page, size));
    }

    @GetMapping("/series")
    public Result<HoldingSeriesDto> getHoldingSeries(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "penetrationMode", defaultValue = "DIRECT") String penetrationMode,
            @RequestParam(value = "dimension", defaultValue = "SEC_TYPE") String dimension) {
        return Result.ok(holdingService.getHoldingSeries(
                portIds, startDate, endDate, penetrationMode, dimension));
    }

    @GetMapping("/changes")
    public Result<HoldingChangeDto> getHoldingChanges(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "penetrationMode", defaultValue = "DIRECT") String penetrationMode,
            @RequestParam(value = "dimension", defaultValue = "SEC_TYPE") String dimension) {
        return Result.ok(holdingChangeService.getChanges(
                portIds, startDate, endDate, penetrationMode, dimension));
    }

    @GetMapping("/change-trades")
    public Result<PageResult<HoldingChangeTradeRowDto>> getChangeTrades(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "dimension", defaultValue = "SEC_TYPE") String dimension,
            @RequestParam("category") String category,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(holdingChangeService.getChangeTrades(
                portIds, startDate, endDate, dimension, category, page, size));
    }
}
