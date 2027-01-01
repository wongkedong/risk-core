package com.risk.platform.metric.dto;

import java.util.List;

/**
 * 指标目录热刷新后的物理绑定校验摘要。
 */
public record MetricRefreshResultDto(
        int totalMetrics,
        int validCount,
        List<String> invalidMetricCodes
) {
}
