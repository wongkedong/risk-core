package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 持仓变动下半区直投交易下钻行（TRAN_SIDE / TRADE_MARKET / CUR_CODE 原始码值直出）。
 */
public class HoldingChangeTradeRowDto {

    private String tradeId;
    private String portId;
    private String portName;
    private String secId;
    private String secName;
    private LocalDate tranDate;
    private LocalDate settleDate;
    private String tranSide;
    private String tradeMarket;
    private String curCode;
    private BigDecimal longQuantity;
    private BigDecimal netPrice;
    private BigDecimal fullPrice;
    private BigDecimal longAmount;
    private BigDecimal longTranFee;
    private BigDecimal tranCommision;
    private String counterParty;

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

    public String getPortName() {
        return portName;
    }

    public void setPortName(String portName) {
        this.portName = portName;
    }

    public String getSecId() {
        return secId;
    }

    public void setSecId(String secId) {
        this.secId = secId;
    }

    public String getSecName() {
        return secName;
    }

    public void setSecName(String secName) {
        this.secName = secName;
    }

    public LocalDate getTranDate() {
        return tranDate;
    }

    public void setTranDate(LocalDate tranDate) {
        this.tranDate = tranDate;
    }

    public LocalDate getSettleDate() {
        return settleDate;
    }

    public void setSettleDate(LocalDate settleDate) {
        this.settleDate = settleDate;
    }

    public String getTranSide() {
        return tranSide;
    }

    public void setTranSide(String tranSide) {
        this.tranSide = tranSide;
    }

    public String getTradeMarket() {
        return tradeMarket;
    }

    public void setTradeMarket(String tradeMarket) {
        this.tradeMarket = tradeMarket;
    }

    public String getCurCode() {
        return curCode;
    }

    public void setCurCode(String curCode) {
        this.curCode = curCode;
    }

    public BigDecimal getLongQuantity() {
        return longQuantity;
    }

    public void setLongQuantity(BigDecimal longQuantity) {
        this.longQuantity = longQuantity;
    }

    public BigDecimal getNetPrice() {
        return netPrice;
    }

    public void setNetPrice(BigDecimal netPrice) {
        this.netPrice = netPrice;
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

    public String getCounterParty() {
        return counterParty;
    }

    public void setCounterParty(String counterParty) {
        this.counterParty = counterParty;
    }
}
