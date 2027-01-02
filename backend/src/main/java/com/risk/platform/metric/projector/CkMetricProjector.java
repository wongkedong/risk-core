package com.risk.platform.metric.projector;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.ck.CkSlowQueryLogger;
import com.risk.platform.metric.dto.CkColumnInfoDto;
import com.risk.platform.metric.dto.MetricDefDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * 层级 2 唯一受 ARCH-08 放行的 ClickHouse 只读列投影执行器。
 * 表名锁死 RegisteredCkTable 白名单，列名经 CkColumnValidator 正则校验后按需拼入 SQL 骨架。
 */
@Component
public class CkMetricProjector {

    private final NamedParameterJdbcTemplate ckJdbcTemplate;
    private final CkColumnValidator columnValidator;

    @Autowired
    public CkMetricProjector(
            @Qualifier("ckNamedParameterJdbcTemplate") NamedParameterJdbcTemplate ckJdbcTemplate,
            CkColumnValidator columnValidator) {
        this.ckJdbcTemplate = ckJdbcTemplate;
        this.columnValidator = columnValidator;
    }

    public CkMetricProjector(CkColumnValidator columnValidator,
                             @Qualifier("ckNamedParameterJdbcTemplate") NamedParameterJdbcTemplate ckJdbcTemplate) {
        this(ckJdbcTemplate, columnValidator);
    }

    /** 锚点总数：仅统计白名单日频宽表。 */
    public long countAnchor(RegisteredCkTable table, Collection<String> portIds,
                            LocalDate startDate, LocalDate endDate) {
        RegisteredCkTable anchor = requireDailyTable(table);
        validatePortIds(portIds);
        validateDates(startDate, endDate);
        String sql = "SELECT count() FROM " + anchor.tableName()
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue("startDate", startDate)
                .addValue("endDate", endDate);
        Long count = CkSlowQueryLogger.timed("CkMetricProjector.countAnchor",
                () -> ckJdbcTemplate.queryForObject(sql, params, Long.class));
        return count == null ? 0L : count;
    }

    /** 固定优先级锚点分页：按 VALID_DATE DESC, PORT_ID ASC 取当页键列表。 */
    public List<ProjectedKey> selectAnchorKeysPage(RegisteredCkTable table, Collection<String> portIds,
                                                   LocalDate startDate, LocalDate endDate,
                                                   int page, int size) {
        RegisteredCkTable anchor = requireDailyTable(table);
        validatePortIds(portIds);
        validateDates(startDate, endDate);
        validatePage(page, size);
        String sql = "SELECT PORT_ID, VALID_DATE FROM " + anchor.tableName()
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate"
                + " ORDER BY VALID_DATE DESC, PORT_ID ASC LIMIT :size OFFSET :offset";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue("startDate", startDate)
                .addValue("endDate", endDate)
                .addValue("size", size)
                .addValue("offset", (long) (page - 1) * size);
        return CkSlowQueryLogger.timed("CkMetricProjector.selectAnchorKeysPage",
                () -> ckJdbcTemplate.query(sql, params,
                        (rs, rowNum) -> new ProjectedKey(rs.getString("PORT_ID"),
                                CkHoldingProjectorHelper.readDate(rs, "VALID_DATE"))));
    }

    /** 按当前页命中的 portIds 与日期边界批量点查，仅 SELECT 键列与勾选物理列。 */
    public List<ProjectedRow> projectByDateBounds(RegisteredCkTable table, List<MetricDefDto> metricDefs,
                                                   Collection<String> portIds, LocalDate minDate, LocalDate maxDate) {
        RegisteredCkTable target = requireDailyTable(table);
        validatePortIds(portIds);
        validateDates(minDate, maxDate);
        if (metricDefs == null || metricDefs.isEmpty()) {
            return List.of();
        }
        List<String> columns = CkHoldingProjectorHelper.validateDefsAndCollectColumns(
                target, metricDefs, columnValidator);
        return project(target, metricDefs, columns, portIds, minDate, maxDate, "minDate", "maxDate", "");
    }

    /** 多组合区间趋势查询：按 VALID_DATE ASC, PORT_ID ASC 输出强类型投影行。 */
    public List<ProjectedRow> projectTrendRows(RegisteredCkTable table, List<MetricDefDto> metricDefs,
                                               Collection<String> portIds, LocalDate startDate, LocalDate endDate) {
        RegisteredCkTable target = requireDailyTable(table);
        validatePortIds(portIds);
        validateDates(startDate, endDate);
        if (metricDefs == null || metricDefs.isEmpty()) {
            return List.of();
        }
        List<String> columns = CkHoldingProjectorHelper.validateDefsAndCollectColumns(
                target, metricDefs, columnValidator);
        return project(target, metricDefs, columns, portIds, startDate, endDate,
                "startDate", "endDate", " ORDER BY VALID_DATE ASC, PORT_ID ASC");
    }

    /** 持仓事实表总数统计：四态穿透 + _sign = 1 过滤。 */
    public long countHoldingRows(Collection<String> portIds, Collection<String> penTypes,
                                 LocalDate startDate, LocalDate endDate) {
        validatePortIds(portIds);
        validatePenTypes(penTypes);
        validateDates(startDate, endDate);
        String sql = CkHoldingProjectorHelper.buildHoldingCountSql(
                RegisteredCkTable.VW_TAG_VAL_PT_DETAIL.tableName());
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue("penTypes", penTypes)
                .addValue("startDate", startDate)
                .addValue("endDate", endDate);
        Long count = CkSlowQueryLogger.timed("CkMetricProjector.countHoldingRows",
                () -> ckJdbcTemplate.queryForObject(sql, params, Long.class));
        return count == null ? 0L : count;
    }

    /** 持仓事实分页投影：按确定性排序键防止翻页漂移，仅裁剪勾选物理列。 */
    public List<HoldingProjectedRow> projectHoldingPage(List<MetricDefDto> metricDefs,
                                                        Collection<String> portIds,
                                                        Collection<String> penTypes,
                                                        LocalDate startDate, LocalDate endDate,
                                                        int page, int size) {
        validatePortIds(portIds);
        validatePenTypes(penTypes);
        validateDates(startDate, endDate);
        validatePage(page, size);
        List<MetricDefDto> defs = metricDefs == null ? List.of() : metricDefs;
        List<String> columns = CkHoldingProjectorHelper.validateDefsAndCollectColumns(
                RegisteredCkTable.VW_TAG_VAL_PT_DETAIL, defs, columnValidator);
        String sql = CkHoldingProjectorHelper.buildHoldingPageSql(
                RegisteredCkTable.VW_TAG_VAL_PT_DETAIL.tableName(), columns);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue("penTypes", penTypes)
                .addValue("startDate", startDate)
                .addValue("endDate", endDate)
                .addValue("size", size)
                .addValue("offset", (long) (page - 1) * size);
        RowMapper<HoldingProjectedRow> rowMapper =
                (rs, rowNum) -> CkHoldingProjectorHelper.mapHoldingRow(rs, defs);
        return CkSlowQueryLogger.timed("CkMetricProjector.projectHoldingPage",
                () -> ckJdbcTemplate.query(sql, params, rowMapper));
    }

    /** 证券拉链维表批量投影：按日期区间与 _sign = 1 取候选拉链行，由上层按日精确匹配。 */
    public List<AssetZipperRow> projectAssetZipper(List<MetricDefDto> metricDefs,
                                                   Collection<String> secIds,
                                                   LocalDate minDate, LocalDate maxDate) {
        validateSecIds(secIds);
        validateDates(minDate, maxDate);
        if (metricDefs == null || metricDefs.isEmpty()) {
            return List.of();
        }
        List<String> columns = CkHoldingProjectorHelper.validateDefsAndCollectColumns(
                RegisteredCkTable.DWD_AST_INFO, metricDefs, columnValidator);
        String sql = CkHoldingProjectorHelper.buildAssetZipperSql(
                RegisteredCkTable.DWD_AST_INFO.tableName(), columns);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("secIds", secIds)
                .addValue("minDate", minDate)
                .addValue("maxDate", maxDate);
        RowMapper<AssetZipperRow> rowMapper =
                (rs, rowNum) -> CkHoldingProjectorHelper.mapAssetZipperRow(rs, metricDefs);
        return CkSlowQueryLogger.timed("CkMetricProjector.projectAssetZipper",
                () -> ckJdbcTemplate.query(sql, params, rowMapper));
    }

    /** 交易事实表总数统计：强制前置过滤 + 可选撤销开关，恒定 TRAN_SIDE LIKE 'T%'。 */
    public long countTradeRows(TradeProjectionQuery query) {
        CkTradeProjectorHelper.validateQuery(query);
        String sql = CkTradeProjectorHelper.buildTradeCountSql(
                RegisteredCkTable.DWD_TRN_TRADE.tableName(), query);
        Long count = CkSlowQueryLogger.timed("CkMetricProjector.countTradeRows",
                () -> ckJdbcTemplate.queryForObject(sql, CkTradeProjectorHelper.buildParams(query), Long.class));
        return count == null ? 0L : count;
    }

    /** 交易事实分页投影：按 TRAN_DATE DESC, TRADE_ID DESC 稳定排序，仅裁剪勾选物理列。 */
    public List<TradeProjectedRow> projectTradePage(TradeProjectionQuery query,
                                                    List<MetricDefDto> tradeMetrics, int page, int size) {
        CkTradeProjectorHelper.validateQuery(query);
        validatePage(page, size);
        List<MetricDefDto> defs = tradeMetrics == null ? List.of() : tradeMetrics;
        if (defs.isEmpty()) {
            return List.of();
        }
        List<String> columns = CkHoldingProjectorHelper.validateDefsAndCollectColumns(
                RegisteredCkTable.DWD_TRN_TRADE, defs, columnValidator);
        String sql = CkTradeProjectorHelper.buildTradePageSql(
                RegisteredCkTable.DWD_TRN_TRADE.tableName(), query, columns);
        MapSqlParameterSource params = CkTradeProjectorHelper.buildParams(query)
                .addValue("size", size)
                .addValue("offset", (long) (page - 1) * size);
        RowMapper<TradeProjectedRow> rowMapper =
                (rs, rowNum) -> CkTradeProjectorHelper.mapTradeRow(rs, defs);
        return CkSlowQueryLogger.timed("CkMetricProjector.projectTradePage",
                () -> ckJdbcTemplate.query(sql, params, rowMapper));
    }

    /** 管理端只读探查：查询 CK system.columns 返回物理列名、类型与注释（列顺序升序）。 */
    public List<CkColumnInfoDto> listTableColumns(RegisteredCkTable table) {
        if (table == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "table 不能为空");
        }
        String sql = "SELECT name, type, comment FROM system.columns"
                + " WHERE database = currentDatabase() AND table = :tableName"
                + " ORDER BY position ASC";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tableName", table.tableName());
        return CkSlowQueryLogger.timed("CkMetricProjector.listTableColumns",
                () -> ckJdbcTemplate.query(sql, params, (rs, rowNum) -> new CkColumnInfoDto(
                        rs.getString("name"), rs.getString("type"), rs.getString("comment"), false)));
    }

    /** 证券关键字预查：模糊匹配 dwd_ast_info 证券代码/简称并返回候选 SEC_ID，严禁 CK JOIN。 */
    public List<String> findSecIdsByKeyword(String keyword, LocalDate minDate, LocalDate maxDate) {
        if (keyword == null || keyword.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "secKeyword 不能为空");
        }
        validateDates(minDate, maxDate);
        String sql = "SELECT DISTINCT SEC_ID FROM " + RegisteredCkTable.DWD_AST_INFO.tableName()
                + " WHERE _sign = 1 AND START_DATE <= :maxDate AND END_DATE >= :minDate"
                + " AND (SEC_ID LIKE CONCAT('%', :keyword, '%')"
                + " OR SEC_ABBR LIKE CONCAT('%', :keyword, '%')) LIMIT 500";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("keyword", keyword.trim())
                .addValue("minDate", minDate)
                .addValue("maxDate", maxDate);
        return CkSlowQueryLogger.timed("CkMetricProjector.findSecIdsByKeyword",
                () -> ckJdbcTemplate.queryForList(sql, params, String.class));
    }

    private List<ProjectedRow> project(RegisteredCkTable table, List<MetricDefDto> metricDefs,
                                       List<String> columns, Collection<String> portIds,
                                       LocalDate startDate, LocalDate endDate,
                                       String startParam, String endParam, String orderBy) {
        String sql = "SELECT PORT_ID, VALID_DATE, " + String.join(", ", columns)
                + " FROM " + table.tableName()
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :" + startParam
                + " AND :" + endParam + orderBy;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue(startParam, startDate)
                .addValue(endParam, endDate);
        RowMapper<ProjectedRow> rowMapper = (rs, rowNum) -> new ProjectedRow(
                rs.getString("PORT_ID"),
                CkHoldingProjectorHelper.readDate(rs, "VALID_DATE"),
                CkHoldingProjectorHelper.mapItems(rs, metricDefs));
        return CkSlowQueryLogger.timed("CkMetricProjector.project",
                () -> ckJdbcTemplate.query(sql, params, rowMapper));
    }

    private RegisteredCkTable requireDailyTable(RegisteredCkTable table) {
        if (table == null || !table.isDaily()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅允许对白名单日频宽表执行投影");
        }
        return table;
    }

    private void validatePortIds(Collection<String> portIds) { validateKeys(portIds, "portIds"); }
    private void validatePenTypes(Collection<String> penTypes) { validateKeys(penTypes, "penTypes"); }
    private void validateSecIds(Collection<String> secIds) { validateKeys(secIds, "secIds"); }

    private void validateKeys(Collection<String> keys, String name) {
        if (keys == null || keys.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, name + " 不能为空");
        }
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, name + " 不能包含空值");
            }
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间非法");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分页参数非法");
        }
    }
}
