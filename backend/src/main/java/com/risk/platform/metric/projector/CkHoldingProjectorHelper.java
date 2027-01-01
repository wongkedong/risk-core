package com.risk.platform.metric.projector;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 持仓事实表与证券拉链表投影的纯 SQL 骨架拼装与强类型行映射辅助类（不依赖任何 JdbcTemplate）。
 */
final class CkHoldingProjectorHelper {

    static final Set<String> VALUE_TYPES = Set.of("DECIMAL", "TEXT", "DATE");
    static final String HOLDING_KEY_COLUMNS =
            "PORT_ID, VALID_DATE, SEC_ID, SEC_NAME, PLAN_AST_NAME, ACCOUNT_CLASS_TYPE, PENETRATE_TYPE";
    static final String ASSET_KEY_COLUMNS = "SEC_ID, START_DATE, END_DATE";
    static final String HOLDING_ORDER_BY =
            " ORDER BY VALID_DATE DESC, PORT_ID ASC, FULL_MV DESC, SEC_ID ASC, PLAN_AST_ID ASC,"
                    + " SUB_PORT_ID ASC, ACCOUNT_CLASS_TYPE ASC, PENETRATE_TYPE ASC";
    private static final Set<String> HOLDING_KEY_SET = Set.of(
            "PORT_ID", "VALID_DATE", "SEC_ID", "SEC_NAME", "PLAN_AST_NAME",
            "ACCOUNT_CLASS_TYPE", "PENETRATE_TYPE");
    private static final Set<String> ASSET_KEY_SET = Set.of("SEC_ID", "START_DATE", "END_DATE");

    private CkHoldingProjectorHelper() {
    }

    static List<String> validateDefsAndCollectColumns(RegisteredCkTable table, List<MetricDefDto> defs,
                                                       CkColumnValidator columnValidator) {
        LinkedHashSet<String> columns = new LinkedHashSet<>();
        for (MetricDefDto def : defs) {
            if (def == null || def.metricCode() == null || def.metricCode().isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "指标定义不能为空");
            }
            if (def.sourceTable() != null && !def.sourceTable().isBlank()
                    && !table.tableName().equals(def.sourceTable().trim())) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "指标来源表不属于当前投影表: " + def.metricCode());
            }
            columnValidator.assertSafeColumn(def.sourceColumn());
            if (!VALUE_TYPES.contains(normalizeValueType(def.valueType()))) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "不支持的 value_type: " + def.valueType());
            }
            columns.add(def.sourceColumn());
        }
        return List.copyOf(columns);
    }

    static String buildHoldingCountSql(String tableName) {
        return "SELECT count() FROM " + tableName
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate"
                + " AND PENETRATE_TYPE IN (:penTypes) AND _sign = 1";
    }

    static String buildHoldingPageSql(String tableName, List<String> columns) {
        String selectColumns = mergeColumns(HOLDING_KEY_COLUMNS, HOLDING_KEY_SET, columns);
        return "SELECT " + selectColumns + " FROM " + tableName
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate"
                + " AND PENETRATE_TYPE IN (:penTypes) AND _sign = 1"
                + HOLDING_ORDER_BY + " LIMIT :size OFFSET :offset";
    }

    static String buildAssetZipperSql(String tableName, List<String> columns) {
        String selectColumns = mergeColumns(ASSET_KEY_COLUMNS, ASSET_KEY_SET, columns);
        return "SELECT " + selectColumns + " FROM " + tableName
                + " WHERE SEC_ID IN (:secIds) AND START_DATE <= :maxDate AND END_DATE >= :minDate"
                + " AND _sign = 1";
    }

    static HoldingProjectedRow mapHoldingRow(ResultSet rs, List<MetricDefDto> defs) throws SQLException {
        return new HoldingProjectedRow(
                rs.getString("PORT_ID"),
                readDate(rs, "VALID_DATE"),
                rs.getString("SEC_ID"),
                rs.getString("SEC_NAME"),
                rs.getString("PLAN_AST_NAME"),
                rs.getString("ACCOUNT_CLASS_TYPE"),
                rs.getString("PENETRATE_TYPE"),
                mapItems(rs, defs));
    }

    static AssetZipperRow mapAssetZipperRow(ResultSet rs, List<MetricDefDto> defs) throws SQLException {
        return new AssetZipperRow(
                rs.getString("SEC_ID"),
                readDate(rs, "START_DATE"),
                readDate(rs, "END_DATE"),
                mapItems(rs, defs));
    }

    static List<MetricValueItem> mapItems(ResultSet rs, List<MetricDefDto> defs) throws SQLException {
        List<MetricValueItem> items = new ArrayList<>(defs.size());
        for (MetricDefDto def : defs) {
            String column = def.sourceColumn();
            String valueType = normalizeValueType(def.valueType());
            if ("DECIMAL".equals(valueType)) {
                items.add(new MetricValueItem(def.metricCode(), rs.getBigDecimal(column), null));
            } else if ("DATE".equals(valueType)) {
                items.add(new MetricValueItem(def.metricCode(), null, formatDate(readDate(rs, column))));
            } else {
                items.add(new MetricValueItem(def.metricCode(), null, rs.getString(column)));
            }
        }
        return List.copyOf(items);
    }

    static String normalizeValueType(String valueType) {
        return valueType == null || valueType.isBlank()
                ? "DECIMAL" : valueType.trim().toUpperCase(Locale.ROOT);
    }

    static LocalDate readDate(ResultSet rs, String column) throws SQLException {
        java.sql.Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    static String formatDate(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static String mergeColumns(String keyColumns, Set<String> keySet, List<String> columns) {
        List<String> extras = new ArrayList<>();
        for (String column : columns) {
            if (!keySet.contains(column.toUpperCase(Locale.ROOT))) {
                extras.add(column);
            }
        }
        return extras.isEmpty() ? keyColumns : keyColumns + ", " + String.join(", ", extras);
    }
}
