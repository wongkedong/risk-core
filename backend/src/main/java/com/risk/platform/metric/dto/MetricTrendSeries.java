package com.risk.platform.metric.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 跨模块共享区间走势单条指标序列（零浮点）。
 */
public record MetricTrendSeries(
        String metricCode,
        List<BigDecimal> values
) {
}
