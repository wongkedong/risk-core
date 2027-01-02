package com.risk.platform.metric.dto;

import java.util.List;

/**
 * 管理端指标详情 DTO：全量元数据 + 模块分配列表。
 */
public record AdminMetricDto(
        String metricCode,
        String metricName,
        String categoryCode,
        String categoryName,
        String sourceGroup,
        String metricKind,
        String sourceTable,
        String sourceColumn,
        String valueType,
        String entityGrain,
        String dictType,
        String formatType,
        Integer decimalPlaces,
        String unit,
        Integer trendCapable,
        String description,
        Integer status,
        List<String> moduleKeys
) {
}
