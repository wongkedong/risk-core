package com.risk.analytics.overview.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 多组合趋势单条序列 DTO，values 与全局 dates 日期轴等长对齐。
 */
public record PortfolioMetricTrendSeries(
        String portId,
        String portName,
        String metricCode,
        List<BigDecimal> values
) {
}
