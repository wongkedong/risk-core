package com.risk.analytics.trade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 交易流水条目 DTO（对应 dwd_trn_trade）。
 */
public class TradeItemDto {

    private String tradeId;
    private String portId;
    private LocalDate tranDate;
    private String secId;
    private String tranSide;
    private BigDecimal longQuantity;
    private BigDecimal fullPrice;
    private BigDecimal longAmount;
    private BigDecimal longTranFee;
    private BigDecimal tranCommision;
    private String tranStatus;
    private String dealDep;

    public String getTradeId() {
        return tradeId;
    }

    public void setTradeId(String tradeId) {
        this.tradeId = tradeId;
    }

    public String getPortId() {
        return portId;
    }

    public void setPortId(String portId) {
        this.portId = portId;
    }

    public LocalDate getTranDate() {
        return tranDate;
    }

    public void setTranDate(LocalDate tranDate) {
        this.tranDate = tranDate;
    }

    public String getSecId() {
        return secId;
    }

    public void setSecId(String secId) {
        this.secId = secId;
    }

    public String getTranSide() {
        return tranSide;
    }

    public void setTranSide(String tranSide) {
        this.tranSide = tranSide;
    }

    public BigDecimal getLongQuantity() {
        return longQuantity;
    }

    public void setLongQuantity(BigDecimal longQuantity) {
        this.longQuantity = longQuantity;
    }

    public BigDecimal getFullPrice() {
        return fullPrice;
    }

    public void setFullPrice(BigDecimal fullPrice) {
        this.fullPrice = fullPrice;
    }

    public BigDecimal getLongAmount() {
        return longAmount;
    }

    public void setLongAmount(BigDecimal longAmount) {
        this.longAmount = longAmount;
    }

    public BigDecimal getLongTranFee() {
        return longTranFee;
    }

    public void setLongTranFee(BigDecimal longTranFee) {
        this.longTranFee = longTranFee;
    }

    public BigDecimal getTranCommision() {
        return tranCommision;
    }

    public void setTranCommision(BigDecimal tranCommision) {
        this.tranCommision = tranCommision;
    }

    public String getTranStatus() {
        return tranStatus;
    }

    public void setTranStatus(String tranStatus) {
        this.tranStatus = tranStatus;
    }

    public String getDealDep() {
        return dealDep;
    }

    public void setDealDep(String dealDep) {
        this.dealDep = dealDep;
    }
}
