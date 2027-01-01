package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 持仓变动双截面汇总响应。
 */
public record HoldingChangeDto(
        LocalDate startDate,
        LocalDate endDate,
        String penetrationMode,
        String dimension,
        BigDecimal totalStartMv,
        BigDecimal totalEndMv,
        BigDecimal totalMvChange,
        List<HoldingChangeItemDto> items
) {
}
