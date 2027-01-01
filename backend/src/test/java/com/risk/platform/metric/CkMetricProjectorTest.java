package com.risk.platform.metric;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricRefreshResultDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkColumnValidator;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.HoldingProjectedRow;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import com.risk.platform.metric.projector.TradeProjectedRow;
import com.risk.platform.metric.projector.TradeProjectionQuery;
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

    @Test
    void projectHoldingPagePrunesColumnsAndUsesStableOrdering() {
        MetricDefDto fullMv = def("full_mv", "vw_tag_val_pt_detail", "FULL_MV", "DECIMAL", "HOLDING");
        MetricDefDto planAstName = def("plan_ast_name", "vw_tag_val_pt_detail", "PLAN_AST_NAME",
                "TEXT", "HOLDING");
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(SqlParameterSource.class),
                any(RowMapper.class))).thenReturn(List.of());

        List<HoldingProjectedRow> rows = projector.projectHoldingPage(
                List.of(fullMv, planAstName), List.of("P001"), List.of("00", "11"),
                START, END, 2, 20);

        assertTrue(rows.isEmpty());
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT PORT_ID, VALID_DATE, SEC_ID, SEC_NAME, PLAN_AST_NAME, "
                + "ACCOUNT_CLASS_TYPE, PENETRATE_TYPE, FULL_MV FROM vw_tag_val_pt_detail"), sql);
        assertEquals(1, countOccurrences(sql, "PLAN_AST_NAME"));
        assertTrue(sql.contains("PORT_ID IN (:portIds)"), sql);
        assertTrue(sql.contains("VALID_DATE BETWEEN :startDate AND :endDate"), sql);
        assertTrue(sql.contains("PENETRATE_TYPE IN (:penTypes)"), sql);
        assertTrue(sql.contains("_sign = 1"), sql);
        assertTrue(sql.contains("ORDER BY VALID_DATE DESC, PORT_ID ASC, FULL_MV DESC, SEC_ID ASC, "
                + "PLAN_AST_ID ASC, SUB_PORT_ID ASC, ACCOUNT_CLASS_TYPE ASC, PENETRATE_TYPE ASC"), sql);
        assertTrue(sql.contains("LIMIT :size OFFSET :offset"), sql);
        assertTrue(!sql.toUpperCase().contains("SELECT *"), sql);
        assertTrue(!sql.toUpperCase().contains("FINAL"), sql);
        assertTrue(!sql.toUpperCase().contains("JOIN"), sql);
    }

    @Test
    void projectHoldingPageReadsStrongTypes() throws SQLException {
        MetricDefDto fullMv = def("full_mv", "vw_tag_val_pt_detail", "FULL_MV", "DECIMAL", "HOLDING");
        MetricDefDto planAstName = def("plan_ast_name", "vw_tag_val_pt_detail", "PLAN_AST_NAME",
                "TEXT", "HOLDING");
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("PORT_ID")).thenReturn("P001");
        when(rs.getDate("VALID_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2025, 1, 2)));
        when(rs.getString("SEC_ID")).thenReturn("S001");
        when(rs.getString("SEC_NAME")).thenReturn("国债");
        when(rs.getString("PLAN_AST_NAME")).thenReturn("计划A");
        when(rs.getString("ACCOUNT_CLASS_TYPE")).thenReturn("交易性");
        when(rs.getString("PENETRATE_TYPE")).thenReturn("00");
        when(rs.getBigDecimal("FULL_MV")).thenReturn(new BigDecimal("1000.50"));
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<HoldingProjectedRow> rows = projector.projectHoldingPage(
                List.of(fullMv, planAstName), List.of("P001"), List.of("00"), START, END, 1, 20);

        assertEquals(1, rows.size());
        HoldingProjectedRow row = rows.get(0);
        assertEquals("P001", row.portId());
        assertEquals(LocalDate.of(2025, 1, 2), row.bizDate());
        assertEquals("S001", row.secId());
        assertEquals("国债", row.secName());
        assertEquals("计划A", row.planAstName());
        assertEquals("交易性", row.accountClassType());
        assertEquals("00", row.penetrateType());
        assertEquals(new BigDecimal("1000.50"), row.items().get(0).numericValue());
        assertEquals("计划A", row.items().get(1).textValue());
    }

    @Test
    void countHoldingRowsAppliesPenetrateAndSignFilters() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<SqlParameterSource> paramsCaptor = ArgumentCaptor.forClass(SqlParameterSource.class);
        when(jdbcTemplate.queryForObject(sqlCaptor.capture(), paramsCaptor.capture(), any(Class.class)))
                .thenReturn(7L);

        long count = projector.countHoldingRows(List.of("P001"), List.of("00", "11"), START, END);

        assertEquals(7L, count);
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT count() FROM vw_tag_val_pt_detail"), sql);
        assertTrue(sql.contains("PENETRATE_TYPE IN (:penTypes)"), sql);
        assertTrue(sql.contains("_sign = 1"), sql);
        assertEquals(List.of("00", "11"), paramsCaptor.getValue().getValue("penTypes"));
    }

    @Test
    void projectAssetZipperUsesDateRangeSignFiltersAndStrongTypes() throws SQLException {
        MetricDefDto secType = def("sec_type", "dwd_ast_info", "SEC_TYPE", "TEXT", "ASSET");
        MetricDefDto rate = def("rate", "dwd_ast_info", "RATE", "DECIMAL", "ASSET");
        MetricDefDto vdate = def("asset_vdate", "dwd_ast_info", "VDATE", "DATE", "ASSET");
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("SEC_ID")).thenReturn("S001");
        when(rs.getDate("START_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2025, 1, 1)));
        when(rs.getDate("END_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2025, 12, 31)));
        when(rs.getString("SEC_TYPE")).thenReturn("债券");
        when(rs.getBigDecimal("RATE")).thenReturn(new BigDecimal("0.0350"));
        when(rs.getDate("VDATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2024, 1, 1)));
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<AssetZipperRow> rows = projector.projectAssetZipper(
                List.of(secType, rate, vdate), List.of("S001"), START, END);

        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT SEC_ID, START_DATE, END_DATE, SEC_TYPE, RATE, VDATE FROM dwd_ast_info"), sql);
        assertTrue(sql.contains("SEC_ID IN (:secIds)"), sql);
        assertTrue(sql.contains("START_DATE <= :maxDate AND END_DATE >= :minDate"), sql);
        assertTrue(sql.contains("_sign = 1"), sql);
        assertTrue(!sql.toUpperCase().contains("SELECT *"), sql);
        assertTrue(!sql.toUpperCase().contains("FINAL"), sql);
        assertTrue(!sql.toUpperCase().contains("JOIN"), sql);
        assertEquals(1, rows.size());
        AssetZipperRow row = rows.get(0);
        assertEquals("S001", row.secId());
        assertEquals(LocalDate.of(2025, 1, 1), row.startDate());
        assertEquals(LocalDate.of(2025, 12, 31), row.endDate());
        assertEquals("债券", row.items().get(0).textValue());
        assertEquals(new BigDecimal("0.0350"), row.items().get(1).numericValue());
        assertEquals("2024-01-01", row.items().get(2).textValue());
    }

    @Test
    void holdingAndAssetProjectionRejectCrossTableOrEmptyKeys() {
        MetricDefDto wrongTable = def("full_mv", "dwd_val_summary", "FULL_MV", "DECIMAL", "HOLDING");
        BizException tableError = assertThrows(BizException.class,
                () -> projector.projectHoldingPage(List.of(wrongTable), List.of("P001"),
                        List.of("00"), START, END, 1, 20));
        assertEquals(ErrorCode.BAD_REQUEST, tableError.getErrorCode());

        MetricDefDto ok = def("sec_type", "dwd_ast_info", "SEC_TYPE", "TEXT", "ASSET");
        BizException keyError = assertThrows(BizException.class,
                () -> projector.projectAssetZipper(List.of(ok), List.of(), START, END));
        assertEquals(ErrorCode.BAD_REQUEST, keyError.getErrorCode());
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void countTradeRowsAppliesFixedGuardsAndCancelSwitch() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.queryForObject(sqlCaptor.capture(), any(SqlParameterSource.class), any(Class.class)))
                .thenReturn(5L);

        TradeProjectionQuery excludeCancelled = new TradeProjectionQuery(
                List.of("P001", "P002"), START, END, List.of("T0"), List.of(), "国泰君安", false);
        assertEquals(5L, projector.countTradeRows(excludeCancelled));
        String excludeSql = sqlCaptor.getValue();
        assertTrue(excludeSql.contains("SELECT count() FROM dwd_trn_trade"), excludeSql);
        assertTrue(excludeSql.contains("PORT_ID IN (:portIds)"), excludeSql);
        assertTrue(excludeSql.contains("TRAN_DATE BETWEEN :startDate AND :endDate"), excludeSql);
        assertTrue(excludeSql.contains("_sign = 1"), excludeSql);
        assertTrue(excludeSql.contains("TRAN_SIDE LIKE 'T%'"), excludeSql);
        assertTrue(excludeSql.contains("SEC_ID IS NOT NULL AND SEC_ID != ''"), excludeSql);
        assertTrue(excludeSql.contains("TRAN_SIDE IN (:tranSides)"), excludeSql);
        assertTrue(excludeSql.contains(
                "(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))"), excludeSql);
        assertTrue(excludeSql.contains("COUNTER_PARTY LIKE CONCAT('%', :counterPartyKeyword, '%')"), excludeSql);
        assertTrue(!excludeSql.toUpperCase().contains("SELECT *"), excludeSql);
        assertTrue(!excludeSql.toUpperCase().contains("FINAL"), excludeSql);
        assertTrue(!excludeSql.toUpperCase().contains("JOIN"), excludeSql);

        TradeProjectionQuery includeCancelled = new TradeProjectionQuery(
                List.of("P001"), START, END, List.of(), List.of("S001"), null, true);
        assertEquals(5L, projector.countTradeRows(includeCancelled));
        String includeSql = sqlCaptor.getAllValues().get(1);
        assertTrue(!includeSql.contains("IS_CANCEL"), includeSql);
        assertTrue(includeSql.contains("SEC_ID IN (:matchedSecIds)"), includeSql);
        assertTrue(!includeSql.contains("tranSides"), includeSql);
        assertTrue(!includeSql.contains("counterPartyKeyword"), includeSql);
    }

    @Test
    void projectTradePagePrunesColumnsUsesStableOrderingAndStrongTypes() throws SQLException {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        MetricDefDto tranSide = def("tran_side", "dwd_trn_trade", "TRAN_SIDE", "TEXT", "TRADE");
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(SqlParameterSource.class),
                any(RowMapper.class))).thenReturn(List.of());

        TradeProjectionQuery query = new TradeProjectionQuery(
                List.of("P001"), START, END, List.of(), List.of(), null, false);
        List<TradeProjectedRow> rows = projector.projectTradePage(query, List.of(longAmount, tranSide), 3, 50);

        assertTrue(rows.isEmpty());
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT TRADE_ID, PORT_ID, TRAN_DATE, SEC_ID, LONG_AMOUNT, TRAN_SIDE"
                + " FROM dwd_trn_trade"), sql);
        assertTrue(sql.contains("TRAN_SIDE LIKE 'T%'"), sql);
        assertTrue(sql.contains("(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))"), sql);
        assertTrue(sql.contains("ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT :size OFFSET :offset"), sql);
        assertTrue(!sql.toUpperCase().contains("SELECT *"), sql);
        assertTrue(!sql.toUpperCase().contains("FINAL"), sql);
        assertTrue(!sql.toUpperCase().contains("JOIN"), sql);

        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("TRADE_ID")).thenReturn("T001");
        when(rs.getString("PORT_ID")).thenReturn("P001");
        when(rs.getDate("TRAN_DATE")).thenReturn(java.sql.Date.valueOf(LocalDate.of(2025, 1, 2)));
        when(rs.getString("SEC_ID")).thenReturn("S001");
        when(rs.getBigDecimal("LONG_AMOUNT")).thenReturn(new BigDecimal("100000.00"));
        when(rs.getString("TRAN_SIDE")).thenReturn("T0");
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<TradeProjectedRow> mapped = projector.projectTradePage(query, List.of(longAmount, tranSide), 1, 20);
        assertEquals(1, mapped.size());
        TradeProjectedRow row = mapped.get(0);
        assertEquals("T001", row.tradeId());
        assertEquals("P001", row.portId());
        assertEquals(LocalDate.of(2025, 1, 2), row.tranDate());
        assertEquals("S001", row.secId());
        assertEquals(new BigDecimal("100000.00"), row.items().get(0).numericValue());
        assertEquals("T0", row.items().get(1).textValue());
    }

    @Test
    void tradeProjectionRejectsCrossTableDefsEmptyPortIdsAndBlankKeyword() {
        MetricDefDto wrongTable = def("long_amount", "vw_tag_val_pt_detail", "LONG_AMOUNT", "DECIMAL", "TRADE");
        TradeProjectionQuery query = new TradeProjectionQuery(
                List.of("P001"), START, END, List.of(), List.of(), null, false);
        BizException tableError = assertThrows(BizException.class,
                () -> projector.projectTradePage(query, List.of(wrongTable), 1, 20));
        assertEquals(ErrorCode.BAD_REQUEST, tableError.getErrorCode());

        TradeProjectionQuery emptyPorts = new TradeProjectionQuery(
                List.of(), START, END, List.of(), List.of(), null, false);
        BizException portError = assertThrows(BizException.class,
                () -> projector.countTradeRows(emptyPorts));
        assertEquals(ErrorCode.BAD_REQUEST, portError.getErrorCode());

        BizException keywordError = assertThrows(BizException.class,
                () -> projector.findSecIdsByKeyword("  ", START, END));
        assertEquals(ErrorCode.BAD_REQUEST, keywordError.getErrorCode());
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void findSecIdsByKeywordBuildsSafeZipperLikeQuery() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.queryForList(sqlCaptor.capture(), any(SqlParameterSource.class), any(Class.class)))
                .thenReturn(List.of("S001"));

        List<String> secIds = projector.findSecIdsByKeyword("国债", START, END);

        assertEquals(List.of("S001"), secIds);
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("SELECT DISTINCT SEC_ID FROM dwd_ast_info"), sql);
        assertTrue(sql.contains("_sign = 1"), sql);
        assertTrue(sql.contains("START_DATE <= :maxDate AND END_DATE >= :minDate"), sql);
        assertTrue(sql.contains("SEC_ID LIKE CONCAT('%', :keyword, '%')"), sql);
        assertTrue(sql.contains("SEC_ABBR LIKE CONCAT('%', :keyword, '%')"), sql);
        assertTrue(sql.contains("LIMIT 500"), sql);
        assertTrue(!sql.toUpperCase().contains("SELECT *"), sql);
        assertTrue(!sql.toUpperCase().contains("FINAL"), sql);
        assertTrue(!sql.toUpperCase().contains("JOIN"), sql);
    }

    private static int countOccurrences(String text, String keyword) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(keyword, index)) >= 0) {
            count++;
            index += keyword.length();
        }
        return count;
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

    private static MetricDefDto def(String code, String table, String column, String valueType,
                                    String entityGrain) {
        return new MetricDefDto(code, code, "TEST", "TEST", "TEST", "PERCENT", 4, "", 1, "",
                1, "DIRECT_COLUMN", table, column, valueType, entityGrain);
    }
}
