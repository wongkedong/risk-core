package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 持仓时序响应：对齐日期轴的总市值与 Top 10 +「其他」分类序列。
 */
public record HoldingSeriesDto(
        LocalDate startDate,
        LocalDate endDate,
        String penetrationMode,
        String dimension,
        List<LocalDate> dates,
        List<BigDecimal> totalMvValues,
        List<HoldingSeriesItemDto> series
) {
}
