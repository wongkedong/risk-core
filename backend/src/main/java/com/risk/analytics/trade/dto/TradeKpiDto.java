package com.risk.analytics.trade.dto;

import java.math.BigDecimal;

/**
 * 交易统计 KPI 聚合结果（MyBatis 结果载体）。
 */
public class TradeKpiDto {

    private long totalCount;
    private BigDecimal totalAmount;
    private BigDecimal totalFee;
    private long secCount;

    public long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(long totalCount) {
        this.totalCount = totalCount;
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

    public long getSecCount() {
        return secCount;
    }

    public void setSecCount(long secCount) {
        this.secCount = secCount;
    }
}
