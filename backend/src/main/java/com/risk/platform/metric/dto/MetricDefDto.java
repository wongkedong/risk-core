package com.risk.platform.metric.dto;

import java.util.Locale;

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
        String valueType,
        String entityGrain,
        String dictType
) {

    public static final String GRAIN_PORTFOLIO = "PORTFOLIO";

    public MetricDefDto {
        entityGrain = entityGrain == null || entityGrain.isBlank()
                ? GRAIN_PORTFOLIO : entityGrain.trim().toUpperCase(Locale.ROOT);
    }

    public MetricDefDto(String metricCode, String metricName, String categoryCode, String categoryName,
                        String sourceGroup, String formatType, Integer decimalPlaces, String unit,
                        Integer trendCapable, String description, Integer sortOrder,
                        String metricKind, String sourceTable, String sourceColumn, String valueType) {
        this(metricCode, metricName, categoryCode, categoryName, sourceGroup, formatType, decimalPlaces,
                unit, trendCapable, description, sortOrder, metricKind, sourceTable, sourceColumn,
                valueType, GRAIN_PORTFOLIO, null);
    }

    public MetricDefDto(String metricCode, String metricName, String categoryCode, String categoryName,
                        String sourceGroup, String formatType, Integer decimalPlaces, String unit,
                        Integer trendCapable, String description, Integer sortOrder,
                        String metricKind, String sourceTable, String sourceColumn, String valueType,
                        String entityGrain) {
        this(metricCode, metricName, categoryCode, categoryName, sourceGroup, formatType, decimalPlaces,
                unit, trendCapable, description, sortOrder, metricKind, sourceTable, sourceColumn,
                valueType, entityGrain, null);
    }

    public MetricDefDto(String metricCode, String metricName, String categoryCode, String categoryName,
                        String sourceGroup, String formatType, Integer decimalPlaces, String unit,
                        Integer trendCapable, String description, Integer sortOrder) {
        this(metricCode, metricName, categoryCode, categoryName, sourceGroup, formatType, decimalPlaces,
                unit, trendCapable, description, sortOrder, "DIRECT_COLUMN", "", "", "DECIMAL",
                GRAIN_PORTFOLIO);
    }
}
