package com.risk.analytics.holding.dto;

import java.math.BigDecimal;

/**
 * 资产配置分类汇总项。
 */
public record AllocationSliceDto(
        String category,
        BigDecimal fullMv,
        BigDecimal mvRatio,
        long holdingCount
) {
}
