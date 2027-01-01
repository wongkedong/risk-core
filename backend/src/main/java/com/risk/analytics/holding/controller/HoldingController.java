package com.risk.analytics.holding.controller;

import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.common.Result;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓分析接口：/api/analytics/holdings/**。
 */
@RestController
@RequestMapping("/api/analytics/holdings")
public class HoldingController {

    private final HoldingService holdingService;

    public HoldingController(HoldingService holdingService) {
        this.holdingService = holdingService;
    }

    @GetMapping("/penetrate-types")
    public Result<List<String>> getPenetrateTypes(
            @RequestParam("portId") String portId,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate) {
        return Result.ok(holdingService.getPenetrateTypes(portId, bizDate));
    }

    @GetMapping
    public Result<List<HoldingItemDto>> getHoldings(
            @RequestParam("portId") String portId,
            @RequestParam("bizDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bizDate,
            @RequestParam(value = "penetrateType", required = false) String penetrateType) {
        return Result.ok(holdingService.getHoldings(portId, bizDate, penetrateType));
    }
}
