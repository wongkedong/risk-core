package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 持仓时序单分类序列：市值序列与占比序列均与日期轴逐位对齐。
 */
public record HoldingSeriesItemDto(
        String category,
        List<BigDecimal> mvValues,
        List<BigDecimal> ratioValues
) {
}
