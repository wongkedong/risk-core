package com.risk.analytics.overview.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 产品总览单日指标 DTO（对应 dwd_val_summary）。
 */
public class OverviewSummaryDto {

    private String portId;
    private LocalDate validDate;
    private BigDecimal nav;
    private BigDecimal ljNav;
    private BigDecimal netAsset;
    private BigDecimal totalAsset;
    private BigDecimal totalLiability;
    private BigDecimal shares;
    private BigDecimal leverRatio;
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

    public BigDecimal getNav() {
        return nav;
    }

    public void setNav(BigDecimal nav) {
        this.nav = nav;
    }

    public BigDecimal getLjNav() {
        return ljNav;
    }

    public void setLjNav(BigDecimal ljNav) {
        this.ljNav = ljNav;
    }

    public BigDecimal getNetAsset() {
        return netAsset;
    }

    public void setNetAsset(BigDecimal netAsset) {
        this.netAsset = netAsset;
    }

    public BigDecimal getTotalAsset() {
        return totalAsset;
    }

    public void setTotalAsset(BigDecimal totalAsset) {
        this.totalAsset = totalAsset;
    }

    public BigDecimal getTotalLiability() {
        return totalLiability;
    }

    public void setTotalLiability(BigDecimal totalLiability) {
        this.totalLiability = totalLiability;
    }

    public BigDecimal getShares() {
        return shares;
    }

    public void setShares(BigDecimal shares) {
        this.shares = shares;
    }

    public BigDecimal getLeverRatio() {
        return leverRatio;
    }

    public void setLeverRatio(BigDecimal leverRatio) {
        this.leverRatio = leverRatio;
    }

    public String getCcy() {
        return ccy;
    }

    public void setCcy(String ccy) {
        this.ccy = ccy;
    }
}
