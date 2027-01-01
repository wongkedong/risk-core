package com.risk.analytics.trade.dto;

import java.math.BigDecimal;

/**
 * 交易统计聚合行（按维度或 SEC_ID 分组，MyBatis 结果载体）。
 */
public class TradeAggRowDto {

    private String category;
    private long tradeCount;
    private BigDecimal totalAmount;
    private BigDecimal totalFee;

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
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

    public BigDecimal getTotalFee() {
        return totalFee;
    }

    public void setTotalFee(BigDecimal totalFee) {
        this.totalFee = totalFee;
    }
}
