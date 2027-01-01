package com.risk.analytics.trade.dto;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 资产交易明细（T%）模板动态投影行：trade 指标 + dwd_ast_info 两步内存拼装。
 */
public record TradeMetricRow(
        String tradeId,
        String portId,
        String portName,
        LocalDate tranDate,
        String secId,
        String secName,
        List<MetricValueItem> items
) {
}
