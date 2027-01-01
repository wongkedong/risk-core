package com.risk.analytics.overview.dto;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 模板驱动产品总览快照响应 DTO。
 */
public record OverviewSnapshotDto(
        String portId,
        LocalDate bizDate,
        Long templateId,
        List<MetricValueItem> items
) {
}
