package com.risk.analytics.trade;

import com.risk.analytics.trade.dto.TradeAggRowDto;
import com.risk.analytics.trade.dto.TradeKpiDto;
import com.risk.analytics.trade.dto.TradeMetricRow;
import com.risk.analytics.trade.dto.TradeSummaryDto;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.analytics.trade.service.TradeService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.TradeProjectedRow;
import com.risk.platform.metric.projector.TradeProjectionQuery;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Phase 3E Task 2 服务层单测：维度分流、撤销开关 SQL 下推与两步内存拼装（全离线）。
 */
class TradeServiceTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);
    private static final LocalDate D = LocalDate.of(2026, 1, 15);

    private TradeCkMapper tradeMapper;
    private PortfolioAccessPolicy accessPolicy;
    private CkMetricProjector projector;
    private MetricTemplateService metricTemplateService;
    private MetaService metaService;
    private TradeService tradeService;

    @BeforeEach
    void setUp() {
        tradeMapper = mock(TradeCkMapper.class);
        accessPolicy = mock(PortfolioAccessPolicy.class);
        projector = mock(CkMetricProjector.class);
        metricTemplateService = mock(MetricTemplateService.class);
        metaService = mock(MetaService.class);
        tradeService = new TradeService(tradeMapper, accessPolicy, projector,
                metricTemplateService, metaService);
        when(metaService.listPortfolios(null)).thenReturn(List.of(portfolio("P1", "稳健一号")));
    }

    @Test
    void permissionGuardRunsBeforeAnyQuery() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));

        assertError(ErrorCode.FORBIDDEN,
                () -> tradeService.getTradeSummary(List.of("P-DENIED"), START, END, "TRAN_SIDE"));
        assertError(ErrorCode.FORBIDDEN,
                () -> tradeService.getTradeRecords(List.of("P-DENIED"), START, END, null,
                        List.of(), null, null, false, 1, 50));
        verifyNoInteractions(tradeMapper, projector, metricTemplateService);
    }

    @Test
    void tradeSummaryTranSideSkipsAssetTable() {
        when(tradeMapper.sumTradeKpis(List.of("P1"), START, END)).thenReturn(kpi(12, "1200.50", "30.25", 5));
        when(tradeMapper.sumTradesDaily(List.of("P1"), START, END)).thenReturn(List.of());
        when(tradeMapper.sumTradesByTranSide(List.of("P1"), START, END)).thenReturn(List.of(
                agg("T0", 8, "1000.00", "20.00"),
                agg("T1", 4, "200.50", "10.25")));

        TradeSummaryDto dto = tradeService.getTradeSummary(List.of("P1"), START, END, "TRAN_SIDE");

        assertEquals("TRAN_SIDE", dto.dimension());
        assertEquals(12L, dto.totalCount());
        assertEquals(new BigDecimal("1200.50"), dto.totalAmount());
        assertEquals(5L, dto.secCount());
        assertEquals(2, dto.distributions().size());
        assertEquals("T0", dto.distributions().get(0).category());
        assertEquals(new BigDecimal("1000.00").divide(new BigDecimal("1200.50"), 6,
                java.math.RoundingMode.HALF_UP), dto.distributions().get(0).amountRatio());
        verifyNoInteractions(projector);
    }

    @Test
    void tradeSummarySecTypeMergesCategoriesByZipper() {
        when(tradeMapper.sumTradeKpis(List.of("P1"), START, END)).thenReturn(kpi(4, "400", "15", 2));
        when(tradeMapper.sumTradesDaily(List.of("P1"), START, END)).thenReturn(List.of());
        when(tradeMapper.sumTradesBySecId(List.of("P1"), START, END)).thenReturn(List.of(
                agg("S1", 3, "300", "10"),
                agg("S2", 1, "100", "5")));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1", "S2")), eq(START), eq(END)))
                .thenReturn(List.of(new AssetZipperRow("S1", START, END,
                        List.of(new MetricValueItem("sec_type", null, "债券")))));

        TradeSummaryDto dto = tradeService.getTradeSummary(List.of("P1"), START, END, "SEC_TYPE");

        assertEquals(2, dto.distributions().size());
        assertEquals("债券", dto.distributions().get(0).category());
        assertEquals(new BigDecimal("0.750000"), dto.distributions().get(0).amountRatio());
        assertEquals("未分类", dto.distributions().get(1).category());
        assertEquals(0, BigDecimal.ONE.compareTo(dto.distributions().stream()
                .map(s -> s.amountRatio()).reduce(BigDecimal.ZERO, BigDecimal::add)));
        verify(tradeMapper).sumTradesBySecId(List.of("P1"), START, END);
    }

    @Test
    void tradeSummaryRejectsUnknownDimensionAndOversizedRange() {
        assertError(ErrorCode.BAD_REQUEST,
                () -> tradeService.getTradeSummary(List.of("P1"), START, END, "PORTFOLIO"));
        assertError(ErrorCode.BAD_REQUEST,
                () -> tradeService.getTradeSummary(List.of("P1"), START, LocalDate.of(2027, 1, 3),
                        "TRAN_SIDE"));
        verifyNoInteractions(tradeMapper, projector);
    }

    @Test
    void tradeRecordsTogglesIncludeCancelledAndAssemblesAssetColumns() {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        MetricDefDto secType = def("sec_type", "dwd_ast_info", "SEC_TYPE", "TEXT", "ASSET");
        when(metricTemplateService.resolveTemplate("trade", 10L))
                .thenReturn(tpl(10L, List.of(longAmount, secType)));
        when(projector.findSecIdsByKeyword("国债", START, END)).thenReturn(List.of("S9"));
        when(projector.countTradeRows(any())).thenReturn(1L);
        when(projector.projectTradePage(any(), anyList(), eq(1), eq(50)))
                .thenReturn(List.of(new TradeProjectedRow("T1", "P1", D, "S1",
                        List.of(new MetricValueItem("long_amount", new BigDecimal("500"), null)))));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END)))
                .thenReturn(List.of(new AssetZipperRow("S1", START, END, List.of(
                        new MetricValueItem("sec_name", null, "国债A"),
                        new MetricValueItem("sec_type", null, "债券")))));

        tradeService.getTradeRecords(List.of("P1"), START, END, 10L, List.of("T0"), "国债",
                "工商银行", false, 1, 50);
        PageResult<TradeMetricRow> page = tradeService.getTradeRecords(List.of("P1"), START, END,
                10L, List.of("T0"), "国债", "工商银行", true, 1, 50);

        ArgumentCaptor<TradeProjectionQuery> captor = ArgumentCaptor.forClass(TradeProjectionQuery.class);
        verify(projector, times(2)).countTradeRows(captor.capture());
        List<TradeProjectionQuery> queries = captor.getAllValues();
        assertFalse(queries.get(0).includeCancelled());
        assertTrue(queries.get(1).includeCancelled());
        assertEquals(List.of("T0"), queries.get(0).tranSides());
        assertEquals("工商银行", queries.get(0).counterPartyKeyword());
        assertEquals(List.of("S9", "国债"), queries.get(0).matchedSecIds());

        assertEquals(1L, page.getTotal());
        TradeMetricRow row = page.getItems().get(0);
        assertEquals("T1", row.tradeId());
        assertEquals("P1", row.portId());
        assertEquals("稳健一号", row.portName());
        assertEquals("S1", row.secId());
        assertEquals("国债A", row.secName());
        assertEquals("long_amount", row.items().get(0).metricCode());
        assertEquals(new BigDecimal("500"), row.items().get(0).numericValue());
        assertEquals("sec_type", row.items().get(1).metricCode());
        assertEquals("债券", row.items().get(1).textValue());
    }

    @Test
    void tradeRecordsSecKeywordWithoutMatchKeepsKeywordCandidateAndReturnsEmptyPage() {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        when(metricTemplateService.resolveTemplate("trade", null))
                .thenReturn(tpl(null, List.of(longAmount)));
        when(projector.findSecIdsByKeyword("不存在", START, END)).thenReturn(List.of());
        when(projector.countTradeRows(any())).thenReturn(0L);

        PageResult<TradeMetricRow> page = tradeService.getTradeRecords(List.of("P1"), START, END,
                null, List.of(), "不存在", null, false, 1, 20);

        assertTrue(page.getItems().isEmpty());
        assertEquals(0L, page.getTotal());
        ArgumentCaptor<TradeProjectionQuery> captor = ArgumentCaptor.forClass(TradeProjectionQuery.class);
        verify(projector).countTradeRows(captor.capture());
        assertEquals(List.of("不存在"), captor.getValue().matchedSecIds());
        verify(projector, never()).projectTradePage(any(), any(), anyInt(), anyInt());
    }

    @Test
    void tradeRecordsRejectsInvalidPagingAndOversizedRange() {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        when(metricTemplateService.resolveTemplate(eq("trade"), any()))
                .thenReturn(tpl(null, List.of(longAmount)));

        assertError(ErrorCode.BAD_REQUEST,
                () -> tradeService.getTradeRecords(List.of("P1"), START, END, null, List.of(),
                        null, null, false, 1, 201));
        assertError(ErrorCode.BAD_REQUEST,
                () -> tradeService.getTradeRecords(List.of("P1"), START, LocalDate.of(2027, 1, 3),
                        null, List.of(), null, null, false, 1, 50));
        verifyNoInteractions(tradeMapper, projector);
    }

    private static TradeKpiDto kpi(long totalCount, String amount, String fee, long secCount) {
        TradeKpiDto kpi = new TradeKpiDto();
        kpi.setTotalCount(totalCount);
        kpi.setTotalAmount(new BigDecimal(amount));
        kpi.setTotalFee(new BigDecimal(fee));
        kpi.setSecCount(secCount);
        return kpi;
    }

    private static void assertError(ErrorCode expected, org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(expected, ex.getErrorCode());
    }

    private static TradeAggRowDto agg(String category, long tradeCount, String amount, String fee) {
        TradeAggRowDto row = new TradeAggRowDto();
        row.setCategory(category);
        row.setTradeCount(tradeCount);
        row.setTotalAmount(new BigDecimal(amount));
        row.setTotalFee(new BigDecimal(fee));
        return row;
    }

    private static MetricDefDto def(String code, String table, String column, String valueType,
                                    String entityGrain) {
        return new MetricDefDto(code, code, "CAT", "CAT", "GROUP", "PERCENT", 4, "",
                0, "", 1, "DIRECT_COLUMN", table, column, valueType, entityGrain);
    }

    private static ResolvedTemplate tpl(Long id, List<MetricDefDto> defs) {
        return new ResolvedTemplate(id, "标准成交明细", defs, List.of(), List.of("GROUP"));
    }

    private static PortfolioItemDto portfolio(String portId, String portName) {
        PortfolioItemDto item = new PortfolioItemDto();
        item.setPortId(portId);
        item.setPortName(portName);
        return item;
    }
}
