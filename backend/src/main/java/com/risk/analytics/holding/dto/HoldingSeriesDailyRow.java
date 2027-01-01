package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 持仓时序 CK 按日聚合行：按 (VALID_DATE, SEC_ID, ACCOUNT_CLASS_TYPE, CURRENCY) 汇总 FULL_MV。
 */
public class HoldingSeriesDailyRow {

    private LocalDate bizDate;
    private String secId;
    private String accountClassType;
    private String currency;
    private BigDecimal fullMv;

    public LocalDate getBizDate() {
        return bizDate;
    }

    public void setBizDate(LocalDate bizDate) {
        this.bizDate = bizDate;
    }

    public String getSecId() {
        return secId;
    }

    public void setSecId(String secId) {
        this.secId = secId;
    }

    public String getAccountClassType() {
        return accountClassType;
    }

    public void setAccountClassType(String accountClassType) {
        this.accountClassType = accountClassType;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getFullMv() {
        return fullMv;
    }

    public void setFullMv(BigDecimal fullMv) {
        this.fullMv = fullMv;
    }
}
