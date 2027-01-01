package com.risk.platform.metric.projector;

import java.time.LocalDate;
import java.util.Collection;

/**
 * 交易事实表（dwd_trn_trade）强类型投影查询条件。
 * portIds / 日期区间为强制前置条件；tranSides、matchedSecIds、counterPartyKeyword 为可选过滤；
 * includeCancelled = false（默认）时恒定排除已撤销交易。
 */
public record TradeProjectionQuery(
        Collection<String> portIds,
        LocalDate startDate,
        LocalDate endDate,
        Collection<String> tranSides,
        Collection<String> matchedSecIds,
        String counterPartyKeyword,
        boolean includeCancelled
) {
}
