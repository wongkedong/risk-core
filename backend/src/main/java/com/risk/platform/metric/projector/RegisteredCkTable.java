package com.risk.platform.metric.projector;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 层级 2 受控列投影白名单：仅允许投影以下 ClickHouse 物理表。
 * priority 越小越优先作为日频分页锚点；DWD_PTL_INFO 为静态基础表，不走 CK 分页。
 * entityGrain 标识表对应的实体粒度：PORTFOLIO / HOLDING / ASSET。
 */
public enum RegisteredCkTable {

    DWD_PTL_INFO("dwd_ptl_info", 0, false, "PORTFOLIO"),
    DWD_VAL_SUMMARY("dwd_val_summary", 1, true, "PORTFOLIO"),
    TAG_PTL_PERFORM_DAILY("tag_ptl_perform_daily", 2, true, "PORTFOLIO"),
    TAG_PTL_RISK_DAILY("tag_ptl_risk_daily", 3, true, "PORTFOLIO"),
    TAG_PTL_FIN_DAILY("tag_ptl_fin_daily", 4, true, "PORTFOLIO"),
    TAG_PTL_ASSET_ALLT("tag_ptl_asset_allt", 5, true, "PORTFOLIO"),
    TAG_PTL_INFO("tag_ptl_info", 6, true, "PORTFOLIO"),
    VW_TAG_VAL_PT_DETAIL("vw_tag_val_pt_detail", 7, true, "HOLDING"),
    DWD_AST_INFO("dwd_ast_info", 8, true, "ASSET"),
    DWD_TRN_TRADE("dwd_trn_trade", 9, true, "TRADE");

    private final String tableName;
    private final int priority;
    private final boolean daily;
    private final String entityGrain;

    RegisteredCkTable(String tableName, int priority, boolean daily, String entityGrain) {
        this.tableName = tableName;
        this.priority = priority;
        this.daily = daily;
        this.entityGrain = entityGrain;
    }

    public String tableName() {
        return tableName;
    }

    public int priority() {
        return priority;
    }

    public boolean isDaily() {
        return daily;
    }

    public boolean isStatic() {
        return !daily;
    }

    public String entityGrain() {
        return entityGrain;
    }

    public static boolean isValidGrain(String grain) {
        if (grain == null || grain.isBlank()) {
            return false;
        }
        String normalized = grain.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).anyMatch(table -> table.entityGrain.equals(normalized));
    }

    public static Optional<RegisteredCkTable> findByTableName(String tableName) {
        if (tableName == null || tableName.isBlank()) {
            return Optional.empty();
        }
        String normalized = tableName.trim();
        return Arrays.stream(values())
                .filter(table -> table.tableName.equals(normalized))
                .findFirst();
    }

    public static RegisteredCkTable fromTableName(String tableName) {
        return findByTableName(tableName)
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST,
                        "未授权的 ClickHouse 表名: " + tableName));
    }

    /** 按锚点优先级升序排列的日频宽表。 */
    public static List<RegisteredCkTable> dailyTablesByPriority() {
        return Arrays.stream(values())
                .filter(RegisteredCkTable::isDaily)
                .sorted((a, b) -> Integer.compare(a.priority, b.priority))
                .toList();
    }
}
