package com.risk.platform.report.exec;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.dict.service.DictService;
import com.risk.platform.export.ExportConcurrencyGuard;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.dto.ReportEnrichmentType;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.exec.ReportPublishedCache.PublishedReport;
import com.risk.platform.report.exec.TabularDtos.ReportQueryRequest;
import com.risk.platform.report.exec.TabularDtos.TabularPageResponse;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import com.risk.platform.report.service.ReportConfigCodec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.mock.web.MockHttpServletResponse;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * CkReportExecutor 单测：草稿隔离、内存补齐、精度格式化、50,000 行超限与 429 限流。
 */
class CkReportExecutorTest {

    private static final String CODE = "holding_valuation_ledger";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 31);

    private NamedParameterJdbcTemplate jdbcTemplate;
    private ReportPublishedCache cache;
    private PortfolioAccessPolicy accessPolicy;
    private MetaService metaService;
    private CkMetricProjector ckMetricProjector;
    private ExportConcurrencyGuard concurrencyGuard;
    private DictService dictService;
    private CkReportExecutor executor;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(NamedParameterJdbcTemplate.class);
        cache = mock(ReportPublishedCache.class);
        accessPolicy = mock(PortfolioAccessPolicy.class);
        metaService = mock(MetaService.class);
        ckMetricProjector = mock(CkMetricProjector.class);
        concurrencyGuard = new ExportConcurrencyGuard();
        dictService = mock(DictService.class);
        ReportEnrichmentHelper enrichmentHelper =
                new ReportEnrichmentHelper(metaService, ckMetricProjector);
        ReportTableFormatter tableFormatter =
                new ReportTableFormatter(enrichmentHelper, dictService);
        executor = new CkReportExecutor(jdbcTemplate, cache, accessPolicy,
                enrichmentHelper, concurrencyGuard, tableFormatter);
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void queryEnrichesPortfolioAndAssetFieldsWithPreciseDecimalFormatting() throws Exception {
        when(cache.findPublished(CODE)).thenReturn(publishedReport());
        PortfolioItemDto portfolio = new PortfolioItemDto();
        portfolio.setPortId("P1");
        portfolio.setPortName("稳健一号");
        when(metaService.listPortfolios(null)).thenReturn(List.of(portfolio));
        when(ckMetricProjector.projectAssetZipper(anyList(), anyCollection(), any(), any()))
                .thenReturn(List.of(new AssetZipperRow("S1", LocalDate.of(2020, 1, 1),
                        LocalDate.of(2030, 12, 31), List.of(
                        new MetricValueItem("SEC_NAME", null, "证券A"),
                        new MetricValueItem("SEC_TYPE", null, "债券"),
                        new MetricValueItem("CUSTOMER_NAME", null, "发行人X")))));
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(2L);
        stubPageQuery();

        TabularPageResponse response = executor.query(CODE,
                new ReportQueryRequest(List.of("P1"), DAY, DAY, List.of(), 1, 10));

        assertEquals(2L, response.total());
        assertEquals(2, response.rows().size());
        Map<String, String> values = rowValues(response, 0);
        assertEquals("1234.57", values.get("FULL_MV"));
        assertEquals("稳健一号", values.get("PORT_NAME"));
        assertEquals("证券A", values.get("SEC_NAME"));
        assertEquals("债券", values.get("SEC_TYPE"));
        assertEquals("发行人X", values.get("CUSTOMER_NAME"));
        Map<String, String> nullRow = rowValues(response, 1);
        assertNull(nullRow.get("FULL_MV"));
        verify(accessPolicy).assertCanAccessAll(List.of("P1"));
    }

    @Test
    void unauthorizedPortIsRejectedBeforeAnyCkQuery() {
        when(cache.findPublished(CODE)).thenReturn(publishedReport());
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(any());

        BizException ex = assertThrows(BizException.class, () -> executor.query(CODE,
                new ReportQueryRequest(List.of("P-DENIED"), DAY, DAY, List.of(), 1, 10)));

        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void draftAndDisabledReportsAreExcludedFromPublishedCache() {
        ReportAdminMapper mapper = mock(ReportAdminMapper.class);
        SysReportDefEntity published = defEntity(CODE, "PUBLISHED", 1);
        SysReportDefEntity draft = defEntity("draft_report", "DRAFT", null);
        SysReportDefEntity disabled = defEntity("disabled_report", "DISABLED", null);
        when(mapper.listReports()).thenReturn(List.of(published, draft, disabled));
        when(mapper.findVersion(CODE, 1)).thenReturn(versionEntity(CODE));
        ReportPublishedCache realCache = new ReportPublishedCache(mapper);

        List<UnifiedReportMenuDto> menus = realCache.listMenus();

        assertEquals(1, menus.size());
        assertEquals(CODE, menus.get(0).reportCode());
        assertEquals("menu:report:holding_valuation_ledger", menus.get(0).permissionCode());
        assertEquals(ReportDateMode.AS_OF_DATE, menus.get(0).dateMode());
        BizException ex = assertThrows(BizException.class,
                () -> realCache.findPublished("draft_report"));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("未发布或已下线"));
        verify(mapper, never()).findVersion(eq("draft_report"), any());
        verify(mapper, never()).findVersion(eq("disabled_report"), any());
    }

    @Test
    void exportRejectsOver50000RowsAndReleasesPermit() throws Exception {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(cache.findPublished(CODE)).thenReturn(publishedReport());
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(50_001L);

        BizException ex = assertThrows(BizException.class, () -> executor.export(CODE,
                new ReportQueryRequest(List.of("P1"), DAY, DAY, List.of(), 1, 10),
                new MockHttpServletResponse()));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("50,000"));
        verify(jdbcTemplate, never()).query(anyString(), any(SqlParameterSource.class),
                any(ResultSetExtractor.class));
        ExportConcurrencyGuard.Permit permit = concurrencyGuard.acquire(1L);
        permit.close();
    }

    @Test
    void exportReturns429WhenUserAlreadyHasRunningExport() throws Exception {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(cache.findPublished(CODE)).thenReturn(publishedReport());
        ExportConcurrencyGuard.Permit held = concurrencyGuard.acquire(1L);
        try {
            BizException ex = assertThrows(BizException.class, () -> executor.export(CODE,
                    new ReportQueryRequest(List.of("P1"), DAY, DAY, List.of(), 1, 10),
                    new MockHttpServletResponse()));
            assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());
            verifyNoInteractions(jdbcTemplate);
        } finally {
            held.close();
        }
    }

    private void stubPageQuery() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(3);
        when(metaData.getColumnLabel(1)).thenReturn("PORT_ID");
        when(metaData.getColumnLabel(2)).thenReturn("SEC_ID");
        when(metaData.getColumnLabel(3)).thenReturn("FULL_MV");
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn("P1", "P1");
        when(resultSet.getObject(2)).thenReturn("S1", "S2");
        when(resultSet.getObject(3)).thenReturn(new BigDecimal("1234.565"), null);
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class),
                any(ResultSetExtractor.class)))
                .thenAnswer(invocation -> {
                    ResultSetExtractor<?> extractor = invocation.getArgument(2);
                    return extractor.extractData(resultSet);
                });
    }

    private Map<String, String> rowValues(TabularPageResponse response, int rowIndex) {
        List<String> cells = response.rows().get(rowIndex);
        Map<String, String> values = new java.util.LinkedHashMap<>();
        for (int i = 0; i < response.columns().size(); i++) {
            values.put(response.columns().get(i).columnKey(), cells.get(i));
        }
        return values;
    }

    private PublishedReport publishedReport() {
        List<ReportColumnDef> columns = List.of(
                new ReportColumnDef("PORT_ID", "组合代码", "TEXT", 0, null, true),
                new ReportColumnDef("SEC_ID", "证券代码", "TEXT", 0, null, true),
                new ReportColumnDef("FULL_MV", "全价市值", "AMOUNT", 2, null, true));
        ReportMenuConfig menu = new ReportMenuConfig(
                "report:holding_valuation_ledger", "持仓估值核对台账", "SQL_REPORT",
                "INVESTMENT_ANALYSIS", "ledger-reports",
                "/reports/holding_valuation_ledger", "portfolio-date",
                "menu:report:holding_valuation_ledger", 10);
        return new PublishedReport(CODE, "持仓估值核对台账",
                "SELECT PORT_ID, SEC_ID, FULL_MV FROM vw_tag_val_pt_detail "
                        + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate LIMIT 500",
                ReportDateMode.AS_OF_DATE,
                List.of(ReportEnrichmentType.PORTFOLIO_NAME, ReportEnrichmentType.ASSET_BASIC),
                List.of(new ReportFilterDef("secKeyword", "证券代码", "TEXT", null, false, "")),
                columns, menu, "备注", 1);
    }

    private SysReportDefEntity defEntity(String code, String status, Integer versionNo) {
        SysReportDefEntity entity = new SysReportDefEntity();
        entity.setReportCode(code);
        entity.setReportName("持仓估值核对台账");
        entity.setStatus(status);
        entity.setPublishedVersionNo(versionNo);
        return entity;
    }

    private SysReportVersionEntity versionEntity(String code) {
        SysReportVersionEntity version = new SysReportVersionEntity();
        version.setReportCode(code);
        version.setVersionNo(1);
        version.setReportName("持仓估值核对台账");
        version.setSqlTemplate("SELECT PORT_ID, FULL_MV FROM vw_tag_val_pt_detail "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate LIMIT 100");
        version.setDateMode("AS_OF_DATE");
        version.setEnrichmentTypesJson("[\"PORTFOLIO_NAME\"]");
        version.setFiltersJson("[{\"filterKey\":\"secKeyword\",\"label\":\"证券代码\","
                + "\"filterType\":\"TEXT\",\"dictType\":null,\"required\":false,\"defaultValue\":\"\"}]");
        version.setColumnsJson("[{\"columnKey\":\"PORT_ID\",\"title\":\"组合代码\","
                + "\"formatType\":\"TEXT\",\"decimalPlaces\":0,\"dictType\":null,\"visible\":true}]");
        version.setMenuConfigJson(ReportConfigCodec.write(new ReportMenuConfig(
                "report:holding_valuation_ledger", "持仓估值核对台账", "SQL_REPORT",
                "INVESTMENT_ANALYSIS", "ledger-reports", "/reports/holding_valuation_ledger",
                "portfolio-date", "menu:report:holding_valuation_ledger", 10)));
        return version;
    }
}
