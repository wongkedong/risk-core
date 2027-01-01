package com.risk.analytics.overview.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 多组合多指标区间走势响应 DTO（各序列 values 对齐统一 dates 日期轴）。
 */
public record OverviewTrendDto(
        List<String> portIds,
        LocalDate startDate,
        LocalDate endDate,
        Long templateId,
        List<LocalDate> dates,
        List<PortfolioMetricTrendSeries> series
) {
}
