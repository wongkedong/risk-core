package com.risk.platform.metric.dto;

import java.util.List;

/**
 * 指标模板出参 DTO：isDefault 标记当前用户在该模块下的个人默认模板。
 */
public record MetricTemplateDto(
        Long id,
        String moduleKey,
        String templateName,
        String scope,
        Long ownerUserId,
        boolean isDefault,
        List<String> metricCodes,
        List<String> trendMetricCodes
) {
}
