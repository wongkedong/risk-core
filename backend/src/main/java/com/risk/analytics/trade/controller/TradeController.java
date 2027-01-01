package com.risk.analytics.trade.controller;

import com.risk.analytics.trade.dto.TradeMetricRow;
import com.risk.analytics.trade.dto.TradeSummaryDto;
import com.risk.analytics.trade.service.TradeService;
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
 * 交易分析接口：/api/analytics/trade（卡片 a 交易统计 + 卡片 b 资产交易明细 T%）。
 */
@RestController
@RequestMapping("/api/analytics/trade")
public class TradeController {

    private final TradeService tradeService;

    public TradeController(TradeService tradeService) {
        this.tradeService = tradeService;
    }

    @GetMapping("/summary")
    public Result<TradeSummaryDto> getTradeSummary(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "dimension", required = false) String dimension) {
        return Result.ok(tradeService.getTradeSummary(portIds, startDate, endDate, dimension));
    }

    @GetMapping("/records")
    public Result<PageResult<TradeMetricRow>> getTradeRecords(
            @RequestParam("portIds") List<String> portIds,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "templateId", required = false) Long templateId,
            @RequestParam(value = "tranSides", required = false) List<String> tranSides,
            @RequestParam(value = "secKeyword", required = false) String secKeyword,
            @RequestParam(value = "counterParty", required = false) String counterParty,
            @RequestParam(value = "includeCancelled", defaultValue = "false") boolean includeCancelled,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(tradeService.getTradeRecords(portIds, startDate, endDate, templateId,
                tranSides, secKeyword, counterParty, includeCancelled, page, size));
    }
}
