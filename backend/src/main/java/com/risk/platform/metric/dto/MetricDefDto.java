package com.risk.platform.metric.dto;

/**
 * 指标元数据 DTO：模块无关，供目录查询与 analytics 模板解析共享。
 */
public record MetricDefDto(
        String metricCode,
        String metricName,
        String categoryCode,
        String categoryName,
        String sourceGroup,
        String formatType,
        Integer decimalPlaces,
        String unit,
        Integer trendCapable,
        String description,
        Integer sortOrder,
        String metricKind,
        String sourceTable,
        String sourceColumn,
        String valueType
) {

    public MetricDefDto(String metricCode, String metricName, String categoryCode, String categoryName,
                        String sourceGroup, String formatType, Integer decimalPlaces, String unit,
                        Integer trendCapable, String description, Integer sortOrder) {
        this(metricCode, metricName, categoryCode, categoryName, sourceGroup, formatType, decimalPlaces,
                unit, trendCapable, description, sortOrder, "DIRECT_COLUMN", "", "", "DECIMAL");
    }
}
