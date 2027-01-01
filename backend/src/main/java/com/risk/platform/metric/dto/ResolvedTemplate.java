package com.risk.platform.metric.dto;

import java.util.List;

/**
 * 已解析模板上下文，供 analytics/* 按需查表与顺序映射使用。
 */
public record ResolvedTemplate(
        Long templateId,
        String templateName,
        List<MetricDefDto> metricDefs,
        List<MetricDefDto> trendMetricDefs,
        List<String> sourceGroups
) {
}
