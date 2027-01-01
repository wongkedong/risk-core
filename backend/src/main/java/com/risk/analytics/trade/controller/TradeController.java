package com.risk.analytics.trade.controller;

import com.risk.analytics.trade.dto.TradeItemDto;
import com.risk.analytics.trade.service.TradeService;
import com.risk.common.PageResult;
import com.risk.common.Result;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 交易分析接口：/api/analytics/trades。
 */
@RestController
@RequestMapping("/api/analytics/trades")
public class TradeController {

    private final TradeService tradeService;

    public TradeController(TradeService tradeService) {
        this.tradeService = tradeService;
    }

    @GetMapping
    public Result<PageResult<TradeItemDto>> getTrades(
            @RequestParam("portId") String portId,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return Result.ok(tradeService.getTrades(portId, startDate, endDate, page, size));
    }
}
