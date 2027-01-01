package com.risk.analytics.overview.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 净值序列单点 DTO。
 */
public class NavPointDto {

    private LocalDate validDate;
    private BigDecimal nav;
    private BigDecimal ljNav;
    private BigDecimal netAsset;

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
}
