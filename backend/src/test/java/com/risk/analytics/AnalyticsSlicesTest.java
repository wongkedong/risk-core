package com.risk.analytics;

import com.risk.analytics.overview.controller.OverviewController;
import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.analytics.overview.service.OverviewExportService;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.analytics.overview.service.OverviewSourceCoordinator;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 3B Task 3 离线单测：多宽表并发、锚点自动切换、缺数降级与跨表趋势对齐。
 */
class AnalyticsSlicesTest {

    private static final LocalDate D1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 1, 2);
    private static final LocalDate D3 = LocalDate.of(2026, 1, 3);

    private PortfolioAccessPolicy accessPolicy;
    private CkMetricProjector projector;
    private MetricTemplateService metricTemplateService;
    private MetaService metaService;
    private OverviewService overviewService;

    private final List<MetricDefDto> baseDefs = List.of(
            def("port_id", "dwd_ptl_info", "PORT_ID", "TEXT"),
            def("port_name", "dwd_ptl_info", "PORT_NAME", "TEXT"),
            def("port_type", "dwd_ptl_info", "PORT_TYPE", "TEXT"),
            def("ccy", "dwd_ptl_info", "CCY", "TEXT"),
            def("managers", "dwd_ptl_info", "MANAGERS", "TEXT"),
            def("deal_dept", "dwd_ptl_info", "DEAL_DEPT", "TEXT"),
            def("vdate", "dwd_ptl_info", "VDATE", "DATE"),
            def("mdate", "dwd_ptl_info", "MDATE", "DATE"),
            def("port_stat", "dwd_ptl_info", "PORT_STAT", "TEXT"));
    private final List<MetricDefDto> valDefs = List.of(
            def("nav", "dwd_val_summary", "NAV", "DECIMAL"),
            def("lj_nav", "dwd_val_summary", "LJ_NAV", "DECIMAL"),
            def("net_asset", "dwd_val_summary", "NET_ASSET", "DECIMAL"),
            def("total_asset", "dwd_val_summary", "TOTAL_ASSET", "DECIMAL"),
            def("total_liability", "dwd_val_summary", "LIABILITY", "DECIMAL"),
            def("shares", "dwd_val_summary", "SHARES", "DECIMAL"),
            def("lever_ratio", "dwd_val_summary", "LEVER_RATIO", "DECIMAL"));
    private final List<MetricDefDto> riskDefs = List.of(
            def("ptl_duration", "tag_ptl_risk_daily", "PTL_DURATION", "DECIMAL"),
            def("max_drawdown_1y", "tag_ptl_risk_daily", "MAX_DRAWDOWN_1Y", "DECIMAL"));
    private final List<MetricDefDto> perfDefs = List.of(
            def("port_return_1d", "tag_ptl_perform_daily", "PORT_RETURN_1D", "DECIMAL"));

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        projector = mock(CkMetricProjector.class);
        metricTemplateService = mock(MetricTemplateService.class);
        metaService = mock(MetaService.class);
        OverviewSourceCoordinator coordinator = new OverviewSourceCoordinator(projector, metaService);
        overviewService = new OverviewService(coordinator, accessPolicy, metricTemplateService);
        when(metaService.listPortfolios(null)).thenReturn(List.of(
                portfolio("P1", "稳健一号"), portfolio("P2", "成长二号"), portfolio("P3", "平衡三号")));
        when(metricTemplateService.resolveTemplate("overview", 2L))
                .thenReturn(tpl(2L, baseDefs, List.of(), List.of("BASE_INFO")));
        when(metricTemplateService.resolveTemplate("overview", 6L))
                .thenReturn(tpl(6L, baseDefs, List.of(), List.of("BASE_INFO")));
        when(metricTemplateService.resolveTemplate("overview", 8L))
                .thenReturn(tpl(8L, baseDefs, List.of(valDefs.get(0)), List.of("BASE_INFO", "VAL_SUMMARY")));
        when(metricTemplateService.resolveTemplate("overview", 10L))
                .thenReturn(tpl(10L, riskDefs, List.of(), List.of("RISK_DAILY")));
        when(metricTemplateService.resolveTemplate("overview", 11L))
                .thenReturn(tpl(11L, List.of(valDefs.get(0), valDefs.get(2), perfDefs.get(0)),
                        List.of(), List.of("VAL_SUMMARY", "PERF_DAILY")));
        when(metricTemplateService.resolveTemplate("overview", 12L))
                .thenReturn(tpl(12L, List.of(), List.of(valDefs.get(0), riskDefs.get(0)),
                        List.of("VAL_SUMMARY", "RISK_DAILY")));
    }

    @Test
    void unauthorizedPortIsRejectedBeforeAnyCkOrTemplateQuery() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));

        assertError(ErrorCode.FORBIDDEN,
                () -> overviewService.getRecords(List.of("P-DENIED"), D1, D2, 2L, 1, 50));
        assertError(ErrorCode.FORBIDDEN,
                () -> overviewService.getTrends(List.of("P-DENIED"), D1, D2, 8L));
        verifyNoInteractions(projector, metricTemplateService, metaService);
    }

    @Test
    void baseInfoOnlyTemplateReturnsStaticRowsAndNeverTouchesCk() {
        PageResult<OverviewMetricRow> page = overviewService.getRecords(
                List.of("P1", "P2", "P3"), D1, D2, 2L, 1, 50);

        assertEquals(3L, page.getTotal());
        assertEquals(3, page.getItems().size());
        OverviewMetricRow first = page.getItems().get(0);
        assertEquals("P1", first.portId());
        assertEquals("稳健一号", first.portName());
        assertNull(first.bizDate());
        assertEquals(9, first.items().size());
        assertNull(first.items().get(0).numericValue());
        assertEquals("P1", first.items().get(0).textValue());
        assertEquals("2020-01-01", first.items().get(6).textValue());
        verifyNoInteractions(projector);

        PageResult<OverviewMetricRow> secondPage = overviewService.getRecords(
                List.of("P1", "P2", "P3"), D1, D2, 2L, 2, 2);
        assertEquals(1, secondPage.getItems().size());
        assertEquals("P3", secondPage.getItems().get(0).portId());
        verifyNoInteractions(projector);
    }

    @Test
    void riskOnlyTemplateAutoSelectsRiskAnchorWithoutQueryingValSummary() {
        List<String> portIds = List.of("P1", "P2");
        when(projector.countAnchor(RegisteredCkTable.TAG_PTL_RISK_DAILY, portIds, D1, D2)).thenReturn(1L);
        when(projector.selectAnchorKeysPage(RegisteredCkTable.TAG_PTL_RISK_DAILY, portIds, D1, D2, 1, 50))
                .thenReturn(List.of(new ProjectedKey("P2", D2)));
        when(projector.projectByDateBounds(eq(RegisteredCkTable.TAG_PTL_RISK_DAILY), anyList(),
                eq(List.of("P2")), eq(D2), eq(D2))).thenReturn(List.of(new ProjectedRow(
                "P2", D2, List.of(item("ptl_duration", new BigDecimal("3.5000")),
                item("max_drawdown_1y", new BigDecimal("-0.0500"))))));

        PageResult<OverviewMetricRow> result = overviewService.getRecords(portIds, D1, D2, 10L, 1, 50);

        assertEquals(1, result.getItems().size());
        OverviewMetricRow row = result.getItems().get(0);
        assertEquals("P2", row.portId());
        assertEquals("成长二号", row.portName());
        assertEquals(D2, row.bizDate());
        assertEquals(new BigDecimal("3.5000"), row.items().get(0).numericValue());
        assertEquals(new BigDecimal("-0.0500"), row.items().get(1).numericValue());
        verify(projector, never()).countAnchor(eq(RegisteredCkTable.DWD_VAL_SUMMARY), any(), any(), any());
        verify(projector, never()).projectByDateBounds(eq(RegisteredCkTable.DWD_VAL_SUMMARY),
                anyList(), any(), any(), any());
    }

    @Test
    void multiTableLeftJoinRetainsRowWhenChildTableHasNoData() {
        List<String> portIds = List.of("P1", "P2");
        when(projector.countAnchor(RegisteredCkTable.DWD_VAL_SUMMARY, portIds, D1, D3)).thenReturn(120L);
        when(projector.selectAnchorKeysPage(RegisteredCkTable.DWD_VAL_SUMMARY, portIds, D1, D3, 2, 50))
                .thenReturn(List.of(new ProjectedKey("P2", D2)));
        when(projector.projectByDateBounds(eq(RegisteredCkTable.DWD_VAL_SUMMARY), anyList(),
                eq(List.of("P2")), eq(D2), eq(D2))).thenReturn(List.of(new ProjectedRow(
                "P2", D2, List.of(item("nav", new BigDecimal("2.5000")),
                item("net_asset", new BigDecimal("200.00"))))));
        when(projector.projectByDateBounds(eq(RegisteredCkTable.TAG_PTL_PERFORM_DAILY), anyList(),
                eq(List.of("P2")), eq(D2), eq(D2))).thenReturn(List.of());

        PageResult<OverviewMetricRow> result = overviewService.getRecords(portIds, D1, D3, 11L, 2, 50);

        assertEquals(1, result.getItems().size());
        assertEquals(2, result.getPage());
        assertEquals(50, result.getSize());
        assertEquals(120L, result.getTotal());
        OverviewMetricRow row = result.getItems().get(0);
        assertEquals("P2", row.portId());
        assertEquals(D2, row.bizDate());
        assertEquals(new BigDecimal("2.5000"), row.items().get(0).numericValue());
        assertNull(row.items().get(2).numericValue());
        assertNull(row.items().get(2).textValue());
        assertEquals("port_return_1d", row.items().get(2).metricCode());
    }

    @Test
    void emptyAnchorCountReturnsEmptyPageWithoutChildProjection() {
        when(projector.countAnchor(RegisteredCkTable.TAG_PTL_RISK_DAILY, List.of("P1"), D1, D2))
                .thenReturn(0L);
        PageResult<OverviewMetricRow> result = overviewService.getRecords(
                List.of("P1"), D1, D2, 10L, 1, 50);
        assertTrue(result.getItems().isEmpty());
        verify(projector, never()).selectAnchorKeysPage(any(), any(), any(), any(), eq(1), eq(50));
        verify(projector, never()).projectByDateBounds(any(), anyList(), any(), any(), any());
    }

    @Test
    void recordsAndTrendsRejectSpanOver366DaysAndInvalidRange() {
        LocalDate start = LocalDate.of(2025, 1, 1);
        LocalDate tooFar = LocalDate.of(2026, 2, 10);
        LocalDate exact366 = LocalDate.of(2026, 1, 2);

        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1", "P2"), start, tooFar, 2L, 1, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getTrends(List.of("P1", "P2"), start, tooFar, 8L));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1"), exact366, start, 2L, 1, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getTrends(List.of("P1"), null, exact366, 8L));
        verifyNoInteractions(projector);

        when(projector.projectTrendRows(eq(RegisteredCkTable.DWD_VAL_SUMMARY), anyList(),
                eq(List.of("P1")), eq(start), eq(exact366))).thenReturn(List.of());
        overviewService.getTrends(List.of("P1"), start, exact366, 8L);
        verify(projector).projectTrendRows(eq(RegisteredCkTable.DWD_VAL_SUMMARY), anyList(),
                eq(List.of("P1")), eq(start), eq(exact366));
    }

    @Test
    void batchPortIdsAndPagingBoundariesAreRejected() {
        List<String> twentyOne = IntStream.rangeClosed(1, 21).mapToObj(i -> "P" + i).toList();

        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of(), D1, D2, 2L, 1, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1", " "), D1, D2, 2L, 1, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(twentyOne, D1, D2, 2L, 1, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1"), D1, D2, 2L, 0, 50));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1"), D1, D2, 2L, 1, 0));
        assertError(ErrorCode.BAD_REQUEST,
                () -> overviewService.getRecords(List.of("P1"), D1, D2, 2L, 1, 201));
        verifyNoInteractions(projector, metricTemplateService);
    }

    @Test
    void emptyTrendTemplateShortCircuitsWithoutCkOrMetaQuery() {
        OverviewTrendDto result = overviewService.getTrends(List.of("P1", "P2"), D1, D2, 6L);

        assertEquals(List.of("P1", "P2"), result.portIds());
        assertEquals(6L, result.templateId());
        assertTrue(result.dates().isEmpty());
        assertTrue(result.series().isEmpty());
        verifyNoInteractions(projector);
        verify(metaService, never()).listPortfolios(any());
    }

    @Test
    void crossTableTrendsAlignToUnifiedDateAxis() {
        List<String> portIds = List.of("P1", "P2");
        when(projector.projectTrendRows(eq(RegisteredCkTable.DWD_VAL_SUMMARY), anyList(),
                eq(portIds), eq(D1), eq(D3))).thenReturn(List.of(
                trendRow("P1", D1, "nav", "1.1000"),
                trendRow("P1", D2, "nav", "1.2000"),
                trendRow("P2", D2, "nav", "2.2000"),
                trendRow("P2", D3, "nav", "2.3000")));
        when(projector.projectTrendRows(eq(RegisteredCkTable.TAG_PTL_RISK_DAILY), anyList(),
                eq(portIds), eq(D1), eq(D3))).thenReturn(List.of(
                trendRow("P1", D2, "ptl_duration", "3.5000"),
                trendRow("P2", D1, "ptl_duration", "4.5000")));

        OverviewTrendDto result = overviewService.getTrends(portIds, D1, D3, 12L);

        assertEquals(List.of(D1, D2, D3), result.dates());
        assertEquals(4, result.series().size());
        PortfolioMetricTrendSeries p1Nav = result.series().get(0);
        PortfolioMetricTrendSeries p1Dur = result.series().get(1);
        PortfolioMetricTrendSeries p2Nav = result.series().get(2);
        PortfolioMetricTrendSeries p2Dur = result.series().get(3);
        assertEquals("P1", p1Nav.portId());
        assertEquals("稳健一号", p1Nav.portName());
        assertEquals("nav", p1Nav.metricCode());
        assertEquals(List.of(new BigDecimal("1.1000"), new BigDecimal("1.2000")), p1Nav.values().subList(0, 2));
        assertNull(p1Nav.values().get(2));
        assertEquals("ptl_duration", p1Dur.metricCode());
        assertNull(p1Dur.values().get(0));
        assertEquals(new BigDecimal("3.5000"), p1Dur.values().get(1));
        assertNull(p2Nav.values().get(0));
        assertEquals(new BigDecimal("2.2000"), p2Nav.values().get(1));
        assertEquals(new BigDecimal("2.3000"), p2Nav.values().get(2));
        assertEquals(new BigDecimal("4.5000"), p2Dur.values().get(0));
        assertNull(p2Dur.values().get(2));
    }

    @Test
    void controllersExposeRecordsAndTrendsRoutesOnly() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new OverviewController(overviewService, mock(OverviewExportService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(get("/api/analytics/overview/records")
                        .param("portIds", "P1,P2,P3").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("templateId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.items[0].portName").value("稳健一号"));
        mockMvc.perform(get("/api/analytics/overview/trends")
                        .param("portIds", "P1").param("portIds", "P2")
                        .param("startDate", "2026-01-01").param("endDate", "2026-01-31")
                        .param("templateId", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.portIds.length()").value(2))
                .andExpect(jsonPath("$.data.dates.length()").value(0))
                .andExpect(jsonPath("$.data.series.length()").value(0));
    }

    private static void assertError(ErrorCode expected, org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(expected, ex.getErrorCode());
    }

    private static ResolvedTemplate tpl(Long id, List<MetricDefDto> defs, List<MetricDefDto> trendDefs,
                                        List<String> groups) {
        return new ResolvedTemplate(id, "测试模板", defs, trendDefs, groups);
    }

    private static MetricDefDto def(String code, String table, String column, String valueType) {
        return new MetricDefDto(code, code, "CAT", "CAT", "GROUP", "PERCENT", 4, "",
                1, "", 1, "DIRECT_COLUMN", table, column, valueType);
    }

    private static MetricValueItem item(String code, BigDecimal value) {
        return new MetricValueItem(code, value, null);
    }

    private static ProjectedRow trendRow(String portId, LocalDate date, String code, String value) {
        return new ProjectedRow(portId, date, List.of(item(code, new BigDecimal(value))));
    }

    private static PortfolioItemDto portfolio(String portId, String portName) {
        PortfolioItemDto p = new PortfolioItemDto();
        p.setPortId(portId);
        p.setPortName(portName);
        p.setPortType("集合");
        p.setCcy("CNY");
        p.setManagers("张三");
        p.setDealDept("资管部");
        p.setVdate(LocalDate.of(2020, 1, 1));
        p.setMdate(LocalDate.of(2030, 1, 1));
        p.setPortStat("存续");
        return p;
    }
}
