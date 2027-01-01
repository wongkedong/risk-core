package com.risk.platform.metric.projector;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 交易事实表（dwd_trn_trade）强类型投影行。
 */
public record TradeProjectedRow(
        String tradeId,
        String portId,
        LocalDate tranDate,
        String secId,
        List<MetricValueItem> items
) {
}
