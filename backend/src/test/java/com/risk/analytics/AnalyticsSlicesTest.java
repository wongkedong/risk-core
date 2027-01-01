package com.risk.analytics;

import com.risk.analytics.holding.controller.HoldingController;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.analytics.overview.controller.OverviewController;
import com.risk.analytics.overview.dto.OverviewSnapshotDto;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.analytics.overview.mapper.ck.OverviewCkMapper;
import com.risk.analytics.overview.service.OverviewService;
import com.risk.analytics.trade.controller.TradeController;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.analytics.trade.service.TradeService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricTrendSeries;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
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
 * Phase 2C Task 2 离线单元测试：模板按需查表、空趋势短路、权限拦截与多序列映射。
 */
class AnalyticsSlicesTest {

    private static final List<String> BASE_CODES = List.of(
            "port_id", "port_name", "port_type", "ccy", "managers", "deal_dept", "vdate", "mdate", "port_stat");
    private static final List<String> VAL_CODES = List.of(
            "nav", "lj_nav", "net_asset", "total_asset", "total_liability", "shares", "lever_ratio");

    private PortfolioAccessPolicy accessPolicy;
    private OverviewCkMapper overviewMapper;
    private MetricTemplateService metricTemplateService;
    private MetaService metaService;
    private OverviewService overviewService;
    private HoldingCkMapper holdingMapper;
    private TradeCkMapper tradeMapper;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        overviewMapper = mock(OverviewCkMapper.class);
        metricTemplateService = mock(MetricTemplateService.class);
        metaService = mock(MetaService.class);
        holdingMapper = mock(HoldingCkMapper.class);
        tradeMapper = mock(TradeCkMapper.class);
        overviewService = new OverviewService(overviewMapper, accessPolicy, metricTemplateService, metaService);

        when(metaService.listPortfolios("P1")).thenReturn(List.of(portfolio()));
        when(metricTemplateService.resolveTemplate("overview", 2L))
                .thenReturn(tpl(2L, List.of("BASE_INFO"), BASE_CODES, List.of()));
        when(metricTemplateService.resolveTemplate("overview", 3L))
                .thenReturn(tpl(3L, List.of("VAL_SUMMARY"), VAL_CODES, List.of("nav", "lj_nav", "net_asset")));
        when(metricTemplateService.resolveTemplate("overview", 5L))
                .thenReturn(tpl(5L, List.of("VAL_SUMMARY"), List.of("nav", "net_asset"),
                        List.of("nav", "net_asset")));
        when(metricTemplateService.resolveTemplate("overview", 6L))
                .thenReturn(tpl(6L, List.of("VAL_SUMMARY"), List.of("nav"), List.of()));
    }

    @Test
    void unauthorizedPortIsRejectedBeforeAnyCkQuery() {
        String denied = "P-DENIED";
        LocalDate date = LocalDate.of(2026, 12, 31);
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问该组合: " + denied))
                .when(accessPolicy).assertReadable(denied);

        assertForbidden(() -> overviewService.getSummary(denied, date, null));
        assertForbidden(() -> overviewService.getTrends(denied, date, date, null));
        assertForbidden(() -> new HoldingService(holdingMapper, accessPolicy).getPenetrateTypes(denied, date));
        assertForbidden(() -> new TradeService(tradeMapper, accessPolicy).getTrades(denied, date, date, 1, 50));
        verifyNoInteractions(overviewMapper, holdingMapper, tradeMapper, metricTemplateService);
    }

    @Test
    void baseInfoOnlyTemplateSkipsValSummaryQuery() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        OverviewSnapshotDto snapshot = overviewService.getSummary("P1", date, 2L);

        assertEquals("P1", snapshot.portId());
        assertEquals(date, snapshot.bizDate());
        assertEquals(2L, snapshot.templateId());
        assertEquals(9, snapshot.items().size());
        assertEquals("port_id", snapshot.items().get(0).metricCode());
        assertEquals("P1", snapshot.items().get(0).textValue());
        assertNull(snapshot.items().get(0).numericValue());
        assertEquals("2020-01-01", snapshot.items().get(6).textValue());
        assertEquals("2030-01-01", snapshot.items().get(7).textValue());
        verify(metaService).listPortfolios("P1");
        verifyNoInteractions(overviewMapper);
    }

    @Test
    void valSummaryTemplateReturnsOrderedBigDecimalItemsWithoutMetaQuery() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        when(overviewMapper.selectSummary("P1", date))
                .thenReturn(valRow(date, new BigDecimal("1.2345"), new BigDecimal("123456789012345.67")));

        OverviewSnapshotDto snapshot = overviewService.getSummary("P1", date, 3L);

        assertEquals(7, snapshot.items().size());
        assertEquals(3L, snapshot.templateId());
        assertEquals(new BigDecimal("1.2345"), snapshot.items().get(0).numericValue());
        assertEquals(new BigDecimal("123456789012345.67"), snapshot.items().get(2).numericValue());
        assertNull(snapshot.items().get(0).textValue());
        verify(overviewMapper).selectSummary("P1", date);
        verify(metaService, never()).listPortfolios(anyString());
    }

    @Test
    void emptyTrendTemplateShortCircuitsWithoutCkQuery() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        OverviewTrendDto result = overviewService.getTrends("P1", start, end, 6L);

        assertEquals(6L, result.templateId());
        assertTrue(result.dates().isEmpty());
        assertTrue(result.series().isEmpty());
        verifyNoInteractions(overviewMapper);
    }

    @Test
    void multiSeriesTrendsAlignToDateAxis() {
        LocalDate d1 = LocalDate.of(2026, 1, 1);
        LocalDate d2 = LocalDate.of(2026, 1, 2);
        when(overviewMapper.selectValSeries("P1", d1, d2)).thenReturn(List.of(
                valRow(d1, new BigDecimal("1.1000"), new BigDecimal("100.00")),
                valRow(d2, new BigDecimal("1.2000"), null)));

        OverviewTrendDto result = overviewService.getTrends("P1", d1, d2, 5L);

        assertEquals(List.of(d1, d2), result.dates());
        assertEquals(2, result.series().size());
        MetricTrendSeries navSeries = result.series().get(0);
        MetricTrendSeries assetSeries = result.series().get(1);
        assertEquals("nav", navSeries.metricCode());
        assertEquals(List.of(new BigDecimal("1.1000"), new BigDecimal("1.2000")), navSeries.values());
        assertEquals("net_asset", assetSeries.metricCode());
        assertEquals(new BigDecimal("100.00"), assetSeries.values().get(0));
        assertNull(assetSeries.values().get(1));
    }

    @Test
    void overviewSummaryRejectsBlankPortIdAndNullBizDate() {
        assertBadRequest(() -> overviewService.getSummary(" ", LocalDate.of(2026, 12, 31), null));
        verify(accessPolicy, never()).assertReadable(anyString());
        assertBadRequest(() -> overviewService.getSummary("P1", null, null));
        verify(accessPolicy).assertReadable("P1");
        verifyNoInteractions(overviewMapper);
    }

    @Test
    void overviewTrendsEnforcesSpanAndOrderBoundary() {
        LocalDate start = LocalDate.of(2020, 1, 1);
        LocalDate endTooFar = LocalDate.of(2023, 1, 2);
        LocalDate endExact = LocalDate.of(2023, 1, 1);

        assertBadRequest(() -> overviewService.getTrends("P1", start, endTooFar, null));
        assertBadRequest(() -> overviewService.getTrends("P1", endExact, start, null));
        assertBadRequest(() -> overviewService.getTrends("P1", null, endExact, null));
        verifyNoInteractions(overviewMapper);
    }

    @Test
    void controllersExposeExpectedRoutesAndSnapshotContract() throws Exception {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new OverviewController(overviewService),
                        new HoldingController(new HoldingService(holdingMapper, accessPolicy)),
                        new TradeController(new TradeService(tradeMapper, accessPolicy)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(get("/api/analytics/overview/summary")
                        .param("portId", "P1").param("bizDate", "2026-12-31").param("templateId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.templateId").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(9));
        mockMvc.perform(get("/api/analytics/overview/trends")
                        .param("portId", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("templateId", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dates.length()").value(0))
                .andExpect(jsonPath("$.data.series.length()").value(0));
    }

    private static void assertForbidden(org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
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

    private static PortfolioItemDto portfolio() {
        PortfolioItemDto p = new PortfolioItemDto();
        p.setPortId("P1");
        p.setPortName("稳健一号");
        p.setPortType("集合");
        p.setCcy("CNY");
        p.setManagers("张三");
        p.setDealDept("资管部");
        p.setVdate(LocalDate.of(2020, 1, 1));
        p.setMdate(LocalDate.of(2030, 1, 1));
        p.setPortStat("存续");
        return p;
    }

    private static ValSummaryRow valRow(LocalDate date, BigDecimal nav, BigDecimal netAsset) {
        ValSummaryRow row = new ValSummaryRow();
        row.setPortId("P1");
        row.setValidDate(date);
        row.setNav(nav);
        row.setLjNav(nav);
        row.setNetAsset(netAsset);
        return row;
    }
}
