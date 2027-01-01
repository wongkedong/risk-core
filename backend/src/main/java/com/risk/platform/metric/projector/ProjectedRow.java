package com.risk.platform.metric.projector;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 强类型投影行：按模板指标顺序承载指标值。
 */
public record ProjectedRow(String portId, LocalDate bizDate, List<MetricValueItem> items) {
}
