package com.risk.analytics.trade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 交易统计按日走势点。
 */
public record TradeDailyPointDto(
        LocalDate tranDate,
        long tradeCount,
        BigDecimal totalAmount
) {
}
