package com.risk.analytics.holding.dto;

import java.math.BigDecimal;

/**
 * 组合当日净资产批量点查行（dwd_val_summary.NET_ASSET）。
 */
public class HoldingNetAssetDto {

    private String portId;
    private BigDecimal netAsset;

    public String getPortId() {
        return portId;
    }

    public void setPortId(String portId) {
        this.portId = portId;
    }

    public BigDecimal getNetAsset() {
        return netAsset;
    }

    public void setNetAsset(BigDecimal netAsset) {
        this.netAsset = netAsset;
    }
}
