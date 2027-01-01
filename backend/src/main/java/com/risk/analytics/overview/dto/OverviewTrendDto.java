package com.risk.analytics.overview.dto;

import com.risk.platform.metric.dto.MetricTrendSeries;

import java.time.LocalDate;
import java.util.List;

/**
 * 多指标区间走势响应 DTO（series 与各指标 values 均对齐 dates 日期轴）。
 */
public record OverviewTrendDto(
        String portId,
        LocalDate startDate,
        LocalDate endDate,
        Long templateId,
        List<LocalDate> dates,
        List<MetricTrendSeries> series
) {
}
