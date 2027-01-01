package com.risk.analytics.trade.dto;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.Locale;

/**
 * 交易统计 5 维分布维度：TRAN_SIDE / TRADE_MARKET / COUNTER_PARTY 单表聚合；
 * SEC_TYPE / INDUSTRY_SW 先按 SEC_ID 聚合再反查 dwd_ast_info 内存归并。
 */
public enum TradeSummaryDimension {

    TRAN_SIDE(false, null, null),
    TRADE_MARKET(false, null, null),
    COUNTER_PARTY(false, null, null),
    SEC_TYPE(true, "sec_type", "SEC_TYPE"),
    INDUSTRY_SW(true, "industry_sw", "INDUSTRY_SW");

    private final boolean usesAssetTable;
    private final String assetMetricCode;
    private final String assetColumn;

    TradeSummaryDimension(boolean usesAssetTable, String assetMetricCode, String assetColumn) {
        this.usesAssetTable = usesAssetTable;
        this.assetMetricCode = assetMetricCode;
        this.assetColumn = assetColumn;
    }

    public boolean usesAssetTable() {
        return usesAssetTable;
    }

    public String assetMetricCode() {
        return assetMetricCode;
    }

    public String assetColumn() {
        return assetColumn;
    }

    public static TradeSummaryDimension parse(String value) {
        if (value == null || value.isBlank()) {
            return TRAN_SIDE;
        }
        try {
            return TradeSummaryDimension.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法分布维度: " + value);
        }
    }
}
