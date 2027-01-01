package com.risk.analytics.trade.dto;

import java.math.BigDecimal;

/**
 * 交易统计分布汇总项（占比按 LONG_AMOUNT 计算，全 BigDecimal）。
 */
public record TradeDistSliceDto(
        String category,
        long tradeCount,
        BigDecimal totalAmount,
        BigDecimal totalFee,
        BigDecimal amountRatio
) {
}
