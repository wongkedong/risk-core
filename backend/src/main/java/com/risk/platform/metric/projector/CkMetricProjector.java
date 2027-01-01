package com.risk.platform.metric.projector;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 层级 2 唯一受 ARCH-08 放行的 ClickHouse 只读列投影执行器。
 * 表名锁死 RegisteredCkTable 白名单，列名经 CkColumnValidator 正则校验后按需拼入 SQL 骨架。
 */
@Component
public class CkMetricProjector {

    private static final Set<String> VALUE_TYPES = Set.of("DECIMAL", "TEXT", "DATE");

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
        Long count = ckJdbcTemplate.queryForObject(sql, params, Long.class);
        return count == null ? 0L : count;
    }

    /** 固定优先级锚点分页：按 VALID_DATE DESC, PORT_ID ASC 取当页键列表。 */
    public List<ProjectedKey> selectAnchorKeysPage(RegisteredCkTable table, Collection<String> portIds,
                                                   LocalDate startDate, LocalDate endDate,
                                                   int page, int size) {
        RegisteredCkTable anchor = requireDailyTable(table);
        validatePortIds(portIds);
        validateDates(startDate, endDate);
        if (page < 1 || size < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分页参数非法");
        }
        String sql = "SELECT PORT_ID, VALID_DATE FROM " + anchor.tableName()
                + " WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate"
                + " ORDER BY VALID_DATE DESC, PORT_ID ASC LIMIT :size OFFSET :offset";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("portIds", portIds)
                .addValue("startDate", startDate)
                .addValue("endDate", endDate)
                .addValue("size", size)
                .addValue("offset", (long) (page - 1) * size);
        return ckJdbcTemplate.query(sql, params,
                (rs, rowNum) -> new ProjectedKey(rs.getString("PORT_ID"), readDate(rs, "VALID_DATE")));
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
        List<String> columns = validateDefsAndCollectColumns(target, metricDefs);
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
        List<String> columns = validateDefsAndCollectColumns(target, metricDefs);
        return project(target, metricDefs, columns, portIds, startDate, endDate,
                "startDate", "endDate", " ORDER BY VALID_DATE ASC, PORT_ID ASC");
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
        RowMapper<ProjectedRow> rowMapper = (rs, rowNum) -> mapRow(rs, metricDefs);
        return ckJdbcTemplate.query(sql, params, rowMapper);
    }

    private ProjectedRow mapRow(ResultSet rs, List<MetricDefDto> metricDefs) throws SQLException {
        List<MetricValueItem> items = new ArrayList<>(metricDefs.size());
        for (MetricDefDto def : metricDefs) {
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
        return new ProjectedRow(rs.getString("PORT_ID"), readDate(rs, "VALID_DATE"), List.copyOf(items));
    }

    private List<String> validateDefsAndCollectColumns(RegisteredCkTable table, List<MetricDefDto> defs) {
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

    private RegisteredCkTable requireDailyTable(RegisteredCkTable table) {
        if (table == null || !table.isDaily()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅允许对白名单日频宽表执行投影");
        }
        return table;
    }

    private void validatePortIds(Collection<String> portIds) {
        if (portIds == null || portIds.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portIds 不能为空");
        }
        for (String portId : portIds) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "portIds 不能包含空值");
            }
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间非法");
        }
    }

    private static String normalizeValueType(String valueType) {
        return valueType == null || valueType.isBlank()
                ? "DECIMAL" : valueType.trim().toUpperCase(Locale.ROOT);
    }

    private static LocalDate readDate(ResultSet rs, String column) throws SQLException {
        java.sql.Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    private static String formatDate(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
