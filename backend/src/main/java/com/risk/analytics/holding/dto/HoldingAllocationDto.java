package com.risk.analytics.holding.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 资产配置汇总响应。
 */
public record HoldingAllocationDto(
        LocalDate bizDate,
        String penetrationMode,
        String dimension,
        BigDecimal totalFullMv,
        List<AllocationSliceDto> slices
) {
}
