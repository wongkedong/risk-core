package com.risk.analytics.holding.dto;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 卡片 b 全量资产动态模板行（产品 × 日期 × 资产）。
 */
public record FullAssetMetricRow(
        String portId,
        String portName,
        LocalDate bizDate,
        String secId,
        String secName,
        List<MetricValueItem> items
) {
}
