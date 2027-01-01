package com.risk.analytics.overview.dto;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览分页单行记录 DTO（纯 BASE_INFO 模板时 bizDate 为 null）。
 */
public record OverviewMetricRow(
        String portId,
        String portName,
        LocalDate bizDate,
        List<MetricValueItem> items
) {
}
