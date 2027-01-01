package com.risk.platform.metric.projector;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 证券拉链维表（dwd_ast_info）强类型投影行：由上层按 bizDate 精确匹配有效期区间。
 */
public record AssetZipperRow(
        String secId,
        LocalDate startDate,
        LocalDate endDate,
        List<MetricValueItem> items
) {
}
