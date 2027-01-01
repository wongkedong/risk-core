package com.risk.analytics.holding.dto;

import java.math.BigDecimal;

/**
 * 持仓变动单分类 Diff 项。
 */
public record HoldingChangeItemDto(
        String category,
        BigDecimal startMv,
        BigDecimal startRatio,
        BigDecimal endMv,
        BigDecimal endRatio,
        BigDecimal mvChange,
        BigDecimal mvChangePct,
        BigDecimal ratioChange
) {
}
