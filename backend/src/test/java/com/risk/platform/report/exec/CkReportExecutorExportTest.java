package com.risk.platform.report.exec;

import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.service.DictService;
import com.risk.platform.export.ExportConcurrencyGuard;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.exec.ReportPublishedCache.PublishedReport;
import com.risk.platform.report.exec.TabularDtos.ReportQueryRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.mock.web.MockHttpServletResponse;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 台账流式导出单测：UTF-8 BOM、数值格式化与字典中文翻译，结束时释放并发许可。
 */
class CkReportExecutorExportTest {

    private static final String CODE = "holding_valuation_ledger";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 31);

    private NamedParameterJdbcTemplate jdbcTemplate;
    private ReportPublishedCache cache;
    private ExportConcurrencyGuard concurrencyGuard;
    private CkReportExecutor executor;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(NamedParameterJdbcTemplate.class);
        cache = mock(ReportPublishedCache.class);
        PortfolioAccessPolicy accessPolicy = mock(PortfolioAccessPolicy.class);
        concurrencyGuard = new ExportConcurrencyGuard();
        DictService dictService = mock(DictService.class);
        ReportEnrichmentHelper enrichmentHelper =
                new ReportEnrichmentHelper(mock(MetaService.class), mock(CkMetricProjector.class));
        ReportTableFormatter tableFormatter =
                new ReportTableFormatter(enrichmentHelper, dictService);
        executor = new CkReportExecutor(jdbcTemplate, cache, accessPolicy,
                enrichmentHelper, concurrencyGuard, tableFormatter);
        DictItemDto item = new DictItemDto();
        item.setDictCode("AC");
        item.setDictLabel("摊余成本类");
        when(dictService.listEnabledGroups()).thenReturn(List.of(
                new DictGroupDto("ACCOUNT_CLASS_TYPE", List.of(item))));
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void exportWritesBomCsvWithFormattedNumberAndTranslatedDictLabel() throws Exception {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(cache.findPublished(CODE)).thenReturn(publishedReport());
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(1L);
        ResultSet resultSet = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(3);
        when(metaData.getColumnLabel(1)).thenReturn("PORT_ID");
        when(metaData.getColumnLabel(2)).thenReturn("FULL_MV");
        when(metaData.getColumnLabel(3)).thenReturn("ACCOUNT_CLASS_TYPE");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn("P1");
        when(resultSet.getObject(2)).thenReturn(new BigDecimal("100.5"));
        when(resultSet.getObject(3)).thenReturn("AC");
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class),
                any(ResultSetExtractor.class))).thenAnswer(invocation -> {
                    ResultSetExtractor<?> extractor = invocation.getArgument(2);
                    return extractor.extractData(resultSet);
                });
        MockHttpServletResponse response = new MockHttpServletResponse();

        executor.export(CODE, new ReportQueryRequest(List.of("P1"), DAY, DAY, List.of(), 1, 10),
                response);

        byte[] bytes = response.getContentAsByteArray();
        assertTrue(bytes.length > 3
                && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(csv.contains("组合代码,全价市值,会计分类"));
        assertTrue(csv.contains("P1,100.50,摊余成本类"));
        assertTrue(response.getHeader("Content-Disposition").contains("holding_valuation_ledger.csv"));
        ExportConcurrencyGuard.Permit permit = concurrencyGuard.acquire(1L);
        permit.close();
    }

    private PublishedReport publishedReport() {
        List<ReportColumnDef> columns = List.of(
                new ReportColumnDef("PORT_ID", "组合代码", "TEXT", 0, null, true),
                new ReportColumnDef("FULL_MV", "全价市值", "AMOUNT", 2, null, true),
                new ReportColumnDef("ACCOUNT_CLASS_TYPE", "会计分类", "TEXT", 0,
                        "ACCOUNT_CLASS_TYPE", true));
        ReportMenuConfig menu = new ReportMenuConfig(
                "report:holding_valuation_ledger", "持仓估值核对台账", "SQL_REPORT",
                "INVESTMENT_ANALYSIS", "ledger-reports",
                "/reports/holding_valuation_ledger", "portfolio-date",
                "menu:report:holding_valuation_ledger", 10);
        return new PublishedReport(CODE, "持仓估值核对台账",
                "SELECT PORT_ID, FULL_MV, ACCOUNT_CLASS_TYPE FROM vw_tag_val_pt_detail "
                        + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate LIMIT 500",
                ReportDateMode.AS_OF_DATE, List.of(), List.of(), columns, menu, "备注", 1);
    }
}
