package com.risk.platform.metric;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricRefreshResultDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.projector.CkColumnValidator;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Phase 3B Task 2 单元测试：白名单/列名校验、SQL 列裁剪与强类型直读。
 */
class CkMetricProjectorTest {

    private static final LocalDate START = LocalDate.of(2025, 1, 1);
    private static final LocalDate END = LocalDate.of(2025, 1, 31);

    private NamedParameterJdbcTemplate jdbcTemplate;
    private CkColumnValidator validator;
    private CkMetricProjector projector;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(NamedParameterJdbcTemplate.class);
        validator = new CkColumnValidator(mock(DataSource.class));
        projector = new CkMetricProjector(jdbcTemplate, validator);
    }

    @Test
    void rejectsUnregisteredTableAndUnsafeColumnWithoutSendingSql() {
        MetricDefDto wrongTable = def("nav", "sys_user", "NAV", "DECIMAL");
        BizException tableError = assertThrows(BizException.class,
                () -> projector.projectByDateBounds(RegisteredCkTable.DWD_VAL_SUMMARY,
                        List.of(wrongTable), List.of("P001"), START, END));
        assertEquals(ErrorCode.BAD_REQUEST, tableError.getErrorCode());

        MetricDefDto unsafe = def("nav", "dwd_val_summary", "NAV; DROP TABLE", "DECIMAL");
        BizException columnError = assertThrows(BizException.class,
                () -> projector.projectByDateBounds(RegisteredCkTable.DWD_VAL_SUMMARY,
                        List.of(unsafe), List.of("P001"), START, END));
        assertEquals(ErrorCode.BAD_REQUEST, columnError.getErrorCode());

        assertThrows(BizException.class, () -> RegisteredCkTable.fromTableName("sys_user"));
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void projectByDateBoundsPrunesColumnsAndBuildsSafeSql() {
        MetricDefDto nav = def("nav", "dwd_val_summary", "NAV", "DECIMAL");
        MetricDefDto netAsset = def("net_asset", "dwd_val_summary", "NET_ASSET", "DECIMAL");
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(SqlParameterSource.class),
                any(RowMapper.class))).thenReturn(List.of());

        List<ProjectedRow> rows = projector.projectByDateBounds(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of(nav, netAsset), List.of("P001"), START, END);

        assertTrue(rows.isEmpty());
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT PORT_ID, VALID_DATE, NAV, NET_ASSET FROM dwd_val_summary"), sql);
        assertTrue(!sql.toUpperCase().contains("SELECT *"), sql);
        assertTrue(!sql.toUpperCase().contains("FINAL"), sql);
        assertTrue(!sql.toUpperCase().contains("JOIN"), sql);
    }

    @Test
    void readsDecimalTextAndDateWithStrongTypes() throws SQLException {
        MetricDefDto duration = def("ptl_duration", "tag_ptl_info", "PTL_DURATION", "DECIMAL");
        MetricDefDto durationText = def("is_duration", "tag_ptl_info", "IS_DURATION", "TEXT");
        MetricDefDto firstOpen = def("first_open_date", "tag_ptl_info", "FIRST_OPEN_DATE", "DATE");
        ResultSet rs = mockResultSet();
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<ProjectedRow> rows = projector.projectByDateBounds(RegisteredCkTable.TAG_PTL_INFO,
                List.of(duration, durationText, firstOpen), List.of("P001"), START, END);

        assertEquals(1, rows.size());
        ProjectedRow row = rows.get(0);
        assertEquals("P001", row.portId());
        assertEquals(LocalDate.of(2025, 1, 2), row.bizDate());
        MetricValueItem decimalItem = row.items().get(0);
        assertEquals("ptl_duration", decimalItem.metricCode());
        assertEquals(new BigDecimal("3.2500"), decimalItem.numericValue());
        assertNull(decimalItem.textValue());
        MetricValueItem textItem = row.items().get(1);
        assertEquals("Y", textItem.textValue());
        assertNull(textItem.numericValue());
        MetricValueItem dateItem = row.items().get(2);
        assertEquals("2024-05-06", dateItem.textValue());
        assertNull(dateItem.numericValue());
    }

    @Test
    void anchorCountAndKeysPageUseNamedParameters() {
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), any(Class.class)))
                .thenReturn(2L);
        ArgumentCaptor<String> keySql = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(keySql.capture(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of(new ProjectedKey("P001", LocalDate.of(2025, 1, 2))));

        assertEquals(2L, projector.countAnchor(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P001"), START, END));
        List<ProjectedKey> keys = projector.selectAnchorKeysPage(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P001"), START, END, 1, 20);
        assertEquals(1, keys.size());
        assertTrue(keySql.getValue().contains("ORDER BY VALID_DATE DESC, PORT_ID ASC"), keySql.getValue());
        assertTrue(keySql.getValue().contains("LIMIT :size OFFSET :offset"), keySql.getValue());
    }

    @Test
    void validatorRejectsInjectionAndValidatesUnknownBinding() {
        assertThrows(BizException.class, () -> validator.assertSafeColumn("NAV; DROP TABLE"));
        assertThrows(BizException.class, () -> validator.assertSafeColumn(""));
        validator.assertSafeColumn("NAV_1");

        MetaMetricEntity bad = new MetaMetricEntity();
        bad.setMetricCode("bad_metric");
        bad.setMetricKind("DIRECT_COLUMN");
        bad.setSourceTable("sys_user");
        bad.setSourceColumn("USERNAME");
        bad.setValueType("TEXT");
        MetricRefreshResultDto result = validator.validateMetrics(List.of(bad));
        assertEquals(1, result.totalMetrics());
        assertEquals(0, result.validCount());
        assertEquals(List.of("bad_metric"), result.invalidMetricCodes());
    }

    @Test
    void trendProjectionAddsStableOrdering() {
        MetricDefDto duration = def("ptl_duration", "tag_ptl_risk_daily", "PTL_DURATION", "DECIMAL");
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(SqlParameterSource.class),
                any(RowMapper.class))).thenReturn(List.of());

        projector.projectTrendRows(RegisteredCkTable.TAG_PTL_RISK_DAILY,
                List.of(duration), List.of("P001"), START, END);

        verify(jdbcTemplate).query(sqlCaptor.capture(), any(SqlParameterSource.class), any(RowMapper.class));
        assertTrue(sqlCaptor.getValue().contains("ORDER BY VALID_DATE ASC, PORT_ID ASC"), sqlCaptor.getValue());
        assertTrue(sqlCaptor.getValue().contains("SELECT PORT_ID, VALID_DATE, PTL_DURATION"), sqlCaptor.getValue());
    }

    private static ResultSet mockResultSet() throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("PORT_ID")).thenReturn("P001");
        when(rs.getDate("VALID_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2025, 1, 2)));
        when(rs.getBigDecimal("PTL_DURATION")).thenReturn(new BigDecimal("3.2500"));
        when(rs.getString("IS_DURATION")).thenReturn("Y");
        when(rs.getDate("FIRST_OPEN_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2024, 5, 6)));
        return rs;
    }

    private static MetricDefDto def(String code, String table, String column, String valueType) {
        return new MetricDefDto(code, code, "TEST", "TEST", "TEST", "PERCENT", 4, "", 1, "",
                1, "DIRECT_COLUMN", table, column, valueType);
    }
}
