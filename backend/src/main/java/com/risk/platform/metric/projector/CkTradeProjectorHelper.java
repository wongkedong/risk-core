package com.risk.platform.metric.projector;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

/**
 * 交易事实表（dwd_trn_trade）投影的 SQL 骨架拼装、查询参数装配与强类型行映射辅助类（不依赖任何 JdbcTemplate）。
 * 固定前置护栏：PORT_ID 白名单 + 日期闭区间 + _sign = 1 + TRAN_SIDE LIKE 'T%' + SEC_ID 非空。
 */
final class CkTradeProjectorHelper {

    static final String TRADE_KEY_COLUMNS = "TRADE_ID, PORT_ID, TRAN_DATE, SEC_ID";
    static final String TRADE_BASE_FILTERS =
            "PORT_ID IN (:portIds) AND TRAN_DATE BETWEEN :startDate AND :endDate"
                    + " AND _sign = 1 AND TRAN_SIDE LIKE 'T%'"
                    + " AND SEC_ID IS NOT NULL AND SEC_ID != ''";
    static final String TRADE_ORDER_BY =
            " ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT :size OFFSET :offset";
    private static final String CANCEL_FILTER =
            " AND (IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))";
    private static final Set<String> TRADE_KEY_SET =
            Set.of("TRADE_ID", "PORT_ID", "TRAN_DATE", "SEC_ID");

    private CkTradeProjectorHelper() {
    }

    /** 按查询条件拼接可选过滤：方向码值、撤销开关、交易对手关键字与证券命中集合。 */
    static String appendOptionalFilters(TradeProjectionQuery query) {
        StringBuilder filters = new StringBuilder();
        if (query.tranSides() != null && !query.tranSides().isEmpty()) {
            filters.append(" AND TRAN_SIDE IN (:tranSides)");
        }
        if (!query.includeCancelled()) {
            filters.append(CANCEL_FILTER);
        }
        if (query.counterPartyKeyword() != null && !query.counterPartyKeyword().isBlank()) {
            filters.append(" AND COUNTER_PARTY LIKE CONCAT('%', :counterPartyKeyword, '%')");
        }
        if (query.matchedSecIds() != null && !query.matchedSecIds().isEmpty()) {
            filters.append(" AND SEC_ID IN (:matchedSecIds)");
        }
        return filters.toString();
    }

    static String buildTradeCountSql(String tableName, TradeProjectionQuery query) {
        return "SELECT count() FROM " + tableName + " WHERE " + TRADE_BASE_FILTERS
                + appendOptionalFilters(query);
    }

    static String buildTradePageSql(String tableName, TradeProjectionQuery query, List<String> columns) {
        String selectColumns = CkHoldingProjectorHelper.mergeColumns(
                TRADE_KEY_COLUMNS, TRADE_KEY_SET, columns);
        return "SELECT " + selectColumns + " FROM " + tableName
                + " WHERE " + TRADE_BASE_FILTERS + appendOptionalFilters(query) + TRADE_ORDER_BY;
    }

    static TradeProjectedRow mapTradeRow(ResultSet rs, List<MetricDefDto> defs) throws SQLException {
        return new TradeProjectedRow(
                rs.getString("TRADE_ID"),
                rs.getString("PORT_ID"),
                CkHoldingProjectorHelper.readDate(rs, "TRAN_DATE"),
                rs.getString("SEC_ID"),
                CkHoldingProjectorHelper.mapItems(rs, defs));
    }

    /** 校验强制前置条件（portIds 与日期闭区间），可选过滤字段允许为空。 */
    static void validateQuery(TradeProjectionQuery query) {
        if (query == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "查询条件不能为空");
        }
        if (query.portIds() == null || query.portIds().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portIds 不能为空");
        }
        for (String portId : query.portIds()) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "portIds 不能包含空值");
            }
        }
        if (query.startDate() == null || query.endDate() == null
                || query.startDate().isAfter(query.endDate())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间非法");
        }
    }

    /** 按 appendOptionalFilters 的同一判定装配命名参数，保证 SQL 子句与参数一一对应。 */
    static MapSqlParameterSource buildParams(TradeProjectionQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", query.portIds())
                .addValue("startDate", query.startDate())
                .addValue("endDate", query.endDate());
        if (query.tranSides() != null && !query.tranSides().isEmpty()) {
            params.addValue("tranSides", query.tranSides());
        }
        if (query.counterPartyKeyword() != null && !query.counterPartyKeyword().isBlank()) {
            params.addValue("counterPartyKeyword", query.counterPartyKeyword().trim());
        }
        if (query.matchedSecIds() != null && !query.matchedSecIds().isEmpty()) {
            params.addValue("matchedSecIds", query.matchedSecIds());
        }
        return params;
    }
}
