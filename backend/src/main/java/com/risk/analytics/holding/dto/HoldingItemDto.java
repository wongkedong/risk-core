package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 持仓明细条目 DTO（对应 vw_tag_val_pt_detail）。
 */
public class HoldingItemDto {

    private String portId;
    private LocalDate validDate;
    private String secId;
    private String secName;
    private String penetrateType;
    private String accountClassType;
    private BigDecimal holdingAmount;
    private BigDecimal fullPrice;
    private BigDecimal fullMv;
    private BigDecimal fullCost;
    private BigDecimal gainloss;
    private BigDecimal netCost;
    private BigDecimal totalGl;
    private BigDecimal urGl;
    private BigDecimal rGl;
    private String ccy;

    public String getPortId() {
        return portId;
    }

    public void setPortId(String portId) {
        this.portId = portId;
    }

    public LocalDate getValidDate() {
        return validDate;
    }

    public void setValidDate(LocalDate validDate) {
        this.validDate = validDate;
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

    public String getPenetrateType() {
        return penetrateType;
    }

    public void setPenetrateType(String penetrateType) {
        this.penetrateType = penetrateType;
    }

    public String getAccountClassType() {
        return accountClassType;
    }

    public void setAccountClassType(String accountClassType) {
        this.accountClassType = accountClassType;
    }

    public BigDecimal getHoldingAmount() {
        return holdingAmount;
    }

    public void setHoldingAmount(BigDecimal holdingAmount) {
        this.holdingAmount = holdingAmount;
    }

    public BigDecimal getFullPrice() {
        return fullPrice;
    }

    public void setFullPrice(BigDecimal fullPrice) {
        this.fullPrice = fullPrice;
    }

    public BigDecimal getFullMv() {
        return fullMv;
    }

    public void setFullMv(BigDecimal fullMv) {
        this.fullMv = fullMv;
    }

    public BigDecimal getFullCost() {
        return fullCost;
    }

    public void setFullCost(BigDecimal fullCost) {
        this.fullCost = fullCost;
    }

    public BigDecimal getGainloss() {
        return gainloss;
    }

    public void setGainloss(BigDecimal gainloss) {
        this.gainloss = gainloss;
    }

    public BigDecimal getNetCost() {
        return netCost;
    }

    public void setNetCost(BigDecimal netCost) {
        this.netCost = netCost;
    }

    public BigDecimal getTotalGl() {
        return totalGl;
    }

    public void setTotalGl(BigDecimal totalGl) {
        this.totalGl = totalGl;
    }

    public BigDecimal getUrGl() {
        return urGl;
    }

    public void setUrGl(BigDecimal urGl) {
        this.urGl = urGl;
    }

    public BigDecimal getRGl() {
        return rGl;
    }

    public void setRGl(BigDecimal rGl) {
        this.rGl = rGl;
    }

    public String getCcy() {
        return ccy;
    }

    public void setCcy(String ccy) {
        this.ccy = ccy;
    }
}
