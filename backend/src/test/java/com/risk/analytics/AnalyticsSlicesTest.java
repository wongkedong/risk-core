package com.risk.analytics;

import com.risk.analytics.overview.controller.OverviewController;
import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.analytics.overview.mapper.ck.OverviewCkMapper;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.ResolvedTemplate;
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
 * Phase 3A Task 2 离线单测：多组合分页、纯静态去重、按需查表、趋势对齐与边界拦截。
 */
class AnalyticsSlicesTest {

    private static final List<String> BASE_CODES = List.of(
            "port_id", "port_name", "port_type", "ccy", "managers", "deal_dept", "vdate", "mdate", "port_stat");
    private static final List<String> VAL_CODES = List.of(
            "nav", "lj_nav", "net_asset", "total_asset", "total_liability", "shares", "lever_ratio");
    private static final LocalDate D1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 1, 2);
    private static final LocalDate D3 = LocalDate.of(2026, 1, 3);

    private PortfolioAccessPolicy accessPolicy;
    private OverviewCkMapper overviewMapper;
    private MetricTemplateService metricTemplateService;
    private MetaService metaService;
    private OverviewService overviewService;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        overviewMapper = mock(OverviewCkMapper.class);
        metricTemplateService = mock(MetricTemplateService.class);
        metaService = mock(MetaService.class);
        overviewService = new OverviewService(overviewMapper, accessPolicy, metricTemplateService, metaService);

        when(metaService.listPortfolios(null)).thenReturn(List.of(
                portfolio("P1", "稳健一号"), portfolio("P2", "成长二号"), portfolio("P3", "平衡三号")));
        when(metricTemplateService.resolveTemplate("overview", 2L))
                .thenReturn(tpl(2L, List.of("BASE_INFO"), BASE_CODES, List.of()));
        when(metricTemplateService.resolveTemplate("overview", 3L))
                .thenReturn(tpl(3L, List.of("VAL_SUMMARY"), VAL_CODES, List.of("nav", "lj_nav", "net_asset")));
        when(metricTemplateService.resolveTemplate("overview", 5L))
                .thenReturn(tpl(5L, List.of("VAL_SUMMARY"), List.of("nav", "net_asset"),
                        List.of("nav", "net_asset")));
        when(metricTemplateService.resolveTemplate("overview", 6L))
                .thenReturn(tpl(6L, List.of("VAL_SUMMARY"), List.of("nav"), List.of()));
        when(metricTemplateService.resolveTemplate("overview", 8L))
                .thenReturn(tpl(8L, List.of("VAL_SUMMARY"), List.of("nav"), List.of("nav")));
    }

    @Test
    void unauthorizedPortIsRejectedBeforeAnyCkOrTemplateQuery() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));

        assertError(ErrorCode.FORBIDDEN,
                () -> overviewService.getRecords(List.of("P-DENIED"), D1, D2, 2L, 1, 50));
        assertError(ErrorCode.FORBIDDEN,
                () -> overviewService.getTrends(List.of("P-DENIED"), D1, D2, 8L));
        verifyNoInteractions(overviewMapper, metricTemplateService);
    }

    @Test
    void baseInfoOnlyTemplateReturnsOneStaticRowPerPortAndNeverTouchesCk() {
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
        verifyNoInteractions(overviewMapper);

        PageResult<OverviewMetricRow> secondPage = overviewService.getRecords(
                List.of("P1", "P2", "P3"), D1, D2, 2L, 2, 2);
        assertEquals(1, secondPage.getItems().size());
        assertEquals("P3", secondPage.getItems().get(0).portId());
        verifyNoInteractions(overviewMapper);
    }

    @Test
    void valSummaryTemplateReturnsPagedRowsWithMetaAssociation() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        when(overviewMapper.countValRecords(List.of("P1", "P2"), start, end)).thenReturn(120L);
        when(overviewMapper.selectValRecordsPage(List.of("P1", "P2"), start, end, 50, 50L))
                .thenReturn(List.of(valRow("P2", D2, new BigDecimal("2.5000"), new BigDecimal("200.00"))));

        PageResult<OverviewMetricRow> result = overviewService.getRecords(
                List.of("P1", "P2"), start, end, 3L, 2, 50);

        assertEquals(1, result.getItems().size());
        assertEquals(2, result.getPage());
        assertEquals(50, result.getSize());
        assertEquals(120L, result.getTotal());
        OverviewMetricRow row = result.getItems().get(0);
        assertEquals("P2", row.portId());
        assertEquals("成长二号", row.portName());
        assertEquals(D2, row.bizDate());
        assertEquals(7, row.items().size());
        assertEquals(new BigDecimal("2.5000"), row.items().get(0).numericValue());
        assertNull(row.items().get(0).textValue());
        verify(overviewMapper).countValRecords(List.of("P1", "P2"), start, end);
        verify(overviewMapper).selectValRecordsPage(List.of("P1", "P2"), start, end, 50, 50L);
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
        verifyNoInteractions(overviewMapper);

        when(overviewMapper.selectValSeriesBatch(List.of("P1"), start, exact366)).thenReturn(List.of());
        overviewService.getTrends(List.of("P1"), start, exact366, 8L);
        verify(overviewMapper).selectValSeriesBatch(List.of("P1"), start, exact366);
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
        verifyNoInteractions(overviewMapper, metricTemplateService);
    }

    @Test
    void emptyTrendTemplateShortCircuitsWithoutCkQuery() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        OverviewTrendDto result = overviewService.getTrends(List.of("P1", "P2"), start, end, 6L);

        assertEquals(List.of("P1", "P2"), result.portIds());
        assertEquals(6L, result.templateId());
        assertTrue(result.dates().isEmpty());
        assertTrue(result.series().isEmpty());
        verifyNoInteractions(overviewMapper);
        verify(metaService, never()).listPortfolios(any());
    }

    @Test
    void multiPortfolioTrendsAlignToUnifiedDateAxis() {
        when(overviewMapper.selectValSeriesBatch(List.of("P1", "P2"), D1, D3)).thenReturn(List.of(
                valRow("P1", D1, new BigDecimal("1.1000"), null),
                valRow("P1", D2, new BigDecimal("1.2000"), null),
                valRow("P2", D2, new BigDecimal("2.2000"), null),
                valRow("P2", D3, new BigDecimal("2.3000"), null)));

        OverviewTrendDto result = overviewService.getTrends(List.of("P1", "P2"), D1, D3, 8L);

        assertEquals(List.of(D1, D2, D3), result.dates());
        assertEquals(2, result.series().size());
        PortfolioMetricTrendSeries p1 = result.series().get(0);
        PortfolioMetricTrendSeries p2 = result.series().get(1);
        assertEquals("P1", p1.portId());
        assertEquals("稳健一号", p1.portName());
        assertEquals("nav", p1.metricCode());
        assertEquals(3, p1.values().size());
        assertEquals(new BigDecimal("1.1000"), p1.values().get(0));
        assertEquals(new BigDecimal("1.2000"), p1.values().get(1));
        assertNull(p1.values().get(2));
        assertEquals("P2", p2.portId());
        assertEquals("成长二号", p2.portName());
        assertNull(p2.values().get(0));
        assertEquals(new BigDecimal("2.2000"), p2.values().get(1));
        assertEquals(new BigDecimal("2.3000"), p2.values().get(2));
        verify(overviewMapper).selectValSeriesBatch(List.of("P1", "P2"), D1, D3);
    }

    @Test
    void baseInfoTemplateWithTrendCodesNeverTouchesCk() {
        when(metricTemplateService.resolveTemplate("overview", 9L))
                .thenReturn(new ResolvedTemplate(9L, "静态模板",
                        List.of(def("port_name", "BASE_INFO")),
                        List.of(def("nav", "VAL_SUMMARY")),
                        List.of("BASE_INFO")));

        OverviewTrendDto result = overviewService.getTrends(List.of("P1"), D1, D2, 9L);

        assertTrue(result.dates().isEmpty());
        assertTrue(result.series().isEmpty());
        verifyNoInteractions(overviewMapper, metaService);
    }

    @Test
    void controllersExposeRecordsAndTrendsRoutesOnly() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new OverviewController(overviewService))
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

    private static ResolvedTemplate tpl(Long id, List<String> groups, List<String> codes, List<String> trendCodes) {
        List<MetricDefDto> defs = codes.stream().map(c -> def(c, groups.get(0))).toList();
        List<MetricDefDto> trendDefs = trendCodes.stream().map(c -> def(c, "VAL_SUMMARY")).toList();
        return new ResolvedTemplate(id, "测试模板", defs, trendDefs, groups);
    }

    private static MetricDefDto def(String code, String group) {
        return new MetricDefDto(code, code, group, group, group,
                "VAL_SUMMARY".equals(group) ? "NAV" : "TEXT", 4, "", 1, "", 0);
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

    private static ValSummaryRow valRow(String portId, LocalDate date, BigDecimal nav, BigDecimal netAsset) {
        ValSummaryRow row = new ValSummaryRow();
        row.setPortId(portId);
        row.setValidDate(date);
        row.setNav(nav);
        row.setLjNav(nav);
        row.setNetAsset(netAsset);
        return row;
    }
}
