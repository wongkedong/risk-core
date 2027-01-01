package com.risk.platform.metric.dto;

import java.math.BigDecimal;

/**
 * 跨模块共享标量快照单条指标值（零浮点）。
 */
public record MetricValueItem(
        String metricCode,
        BigDecimal numericValue,
        String textValue
) {
}
