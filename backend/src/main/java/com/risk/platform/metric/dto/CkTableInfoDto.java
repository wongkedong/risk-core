package com.risk.platform.metric.dto;

import com.risk.platform.metric.projector.RegisteredCkTable;

import java.util.Locale;

/**
 * 已注册 CK 表元信息 DTO：管理端表白名单展示（表名、中文说明、锁定实体粒度）。
 */
public record CkTableInfoDto(
        String tableName,
        String label,
        String entityGrain
) {

    public static CkTableInfoDto of(RegisteredCkTable table) {
        return new CkTableInfoDto(table.tableName(), labelOf(table), table.entityGrain());
    }

    private static String labelOf(RegisteredCkTable table) {
        return switch (table) {
            case DWD_PTL_INFO -> "组合主数据表（静态）";
            case DWD_VAL_SUMMARY -> "组合估值汇总日频宽表";
            case TAG_PTL_PERFORM_DAILY -> "组合业绩日频标签宽表";
            case TAG_PTL_RISK_DAILY -> "组合风险日频标签宽表";
            case TAG_PTL_FIN_DAILY -> "组合财务日频标签宽表";
            case TAG_PTL_ASSET_ALLT -> "组合资产配置日频标签宽表";
            case TAG_PTL_INFO -> "组合信息日频标签宽表";
            case VW_TAG_VAL_PT_DETAIL -> "持仓明细日频事实宽表";
            case DWD_AST_INFO -> "证券资产拉链维表";
            case DWD_TRN_TRADE -> "交易明细日频事实宽表";
        };
    }

    public String normalizedGrain() {
        return entityGrain == null ? null : entityGrain.trim().toUpperCase(Locale.ROOT);
    }
}
