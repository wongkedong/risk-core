package com.risk.analytics.trade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 交易统计按日聚合行（MyBatis 结果载体）。
 */
public class TradeDailyAggDto {

    private LocalDate tranDate;
    private long tradeCount;
    private BigDecimal totalAmount;

    public LocalDate getTranDate() {
        return tranDate;
    }

    public void setTranDate(LocalDate tranDate) {
        this.tranDate = tranDate;
    }

    public long getTradeCount() {
        return tradeCount;
    }

    public void setTradeCount(long tradeCount) {
        this.tradeCount = tradeCount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }
}
