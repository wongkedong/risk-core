package com.risk.analytics.trade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 交易统计响应：KPI 汇总 + 按日走势 + 5 维分布（恒定排除已撤销交易）。
 */
public record TradeSummaryDto(
        LocalDate startDate,
        LocalDate endDate,
        String dimension,
        long totalCount,
        BigDecimal totalAmount,
        BigDecimal totalFee,
        long secCount,
        List<TradeDailyPointDto> dailySeries,
        List<TradeDistSliceDto> distributions
) {
}
