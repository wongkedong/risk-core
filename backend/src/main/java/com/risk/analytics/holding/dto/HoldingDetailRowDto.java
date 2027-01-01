package com.risk.analytics.holding.dto;

import java.math.BigDecimal;

/**
 * 资产配置联动持仓详情行（含占总市值比与占净资产比）。
 */
public record HoldingDetailRowDto(
        String portId,
        String portName,
        String secId,
        String secName,
        String category,
        String accountClassType,
        String penetrateType,
        BigDecimal holdingAmount,
        BigDecimal fullMv,
        BigDecimal fullCost,
        BigDecimal gainloss,
        BigDecimal mvRatio,
        BigDecimal navRatio
) {
}
