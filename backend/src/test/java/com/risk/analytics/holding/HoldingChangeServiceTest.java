package com.risk.analytics.holding;

import com.risk.analytics.holding.controller.HoldingController;
import com.risk.analytics.holding.dto.HoldingChangeDto;
import com.risk.analytics.holding.dto.HoldingChangeTradeRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.mapper.ck.HoldingTradeCkMapper;
import com.risk.analytics.holding.service.HoldingChangeService;
import com.risk.analytics.holding.service.HoldingExportService;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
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
 * Phase 3D Task 2 服务与接口单测：双截面编排、空 matchedSecIds 短路与直投交易下钻。
 */
class HoldingChangeServiceTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);
    private static final LocalDate D1 = LocalDate.of(2026, 1, 2);

    private PortfolioAccessPolicy accessPolicy;
    private HoldingCkMapper holdingMapper;
    private HoldingTradeCkMapper tradeMapper;
    private CkMetricProjector projector;
    private MetaService metaService;
    private HoldingChangeService service;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        holdingMapper = mock(HoldingCkMapper.class);
        tradeMapper = mock(HoldingTradeCkMapper.class);
        projector = mock(CkMetricProjector.class);
        metaService = mock(MetaService.class);
        service = new HoldingChangeService(holdingMapper, tradeMapper, projector,
                accessPolicy, metaService);
        when(metaService.listPortfolios(null)).thenReturn(List.of(portfolio("P1", "稳健一号")));
    }

    @Test
    void changesResolveAssetCategoriesByZipperForEachSection() {
        when(holdingMapper.findHoldings(List.of("P1"), START, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(item("S1", "交易性", "100")));
        when(holdingMapper.findHoldings(List.of("P1"), END, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(item("S1", "交易性", "150")));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END)))
                .thenReturn(List.of(
                        zipper("S1", START, START, text("SEC_TYPE", "债券")),
                        zipper("S1", END, END, text("SEC_TYPE", "基金"))));

        HoldingChangeDto dto = service.getChanges(List.of("P1"), START, END, "DIRECT", "SEC_TYPE");

        assertEquals(2, dto.items().size());
        assertEquals("基金", dto.items().get(0).category());
        assertEquals("债券", dto.items().get(1).category());
        assertEquals(new BigDecimal("50"), dto.totalMvChange());
    }

    @Test
    void changeTradesShortCircuitsWhenNoMatchedSecIdOrNoCandidate() {
        when(tradeMapper.findDistinctTradeSecIds(List.of("P1"), START, END))
                .thenReturn(List.of("S1", "S2"));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1", "S2")), eq(START), eq(END)))
                .thenReturn(List.of(
                        zipper("S1", START, END, text("SEC_TYPE", "股票")),
                        zipper("S2", START, END, text("SEC_TYPE", "基金"))));

        PageResult<HoldingChangeTradeRowDto> noMatch = service.getChangeTrades(
                List.of("P1"), START, END, "SEC_TYPE", "债券", 1, 20);
        assertEquals(0L, noMatch.getTotal());
        assertTrue(noMatch.getItems().isEmpty());
        verify(tradeMapper, never()).countTradesBySecIds(anyList(), any(), any(), anyList());
        verify(tradeMapper, never()).findTradesBySecIds(anyList(), any(), any(), anyList(),
                anyInt(), anyLong());
        verifyNoInteractions(metaService);

        when(tradeMapper.findDistinctTradeSecIds(List.of("P1"), START, END)).thenReturn(List.of());
        assertTrue(service.getChangeTrades(List.of("P1"), START, END, "SEC_TYPE", "债券", 1, 20)
                .getItems().isEmpty());
        verify(projector, never()).projectAssetZipper(anyList(), eq(List.of()), eq(START), eq(END));

        when(tradeMapper.findHoldingSecIdsByAccountClass(
                List.of("P1"), START, END, "交易性", false)).thenReturn(List.of());
        assertTrue(service.getChangeTrades(List.of("P1"), START, END,
                "ACCOUNT_CLASS_TYPE", "交易性", 1, 20).getItems().isEmpty());
        verify(tradeMapper, never()).countTradesBySecIds(anyList(), any(), any(), anyList());
    }

    @Test
    void secTypeTradesFilterByMatchedSecIdsAndBackfillNamesWithFallback() {
        when(tradeMapper.findDistinctTradeSecIds(List.of("P1"), START, END))
                .thenReturn(List.of("S1", "S2", "S3"));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1", "S2", "S3")), eq(START), eq(END)))
                .thenReturn(List.of(
                        zipper("S1", START, START, text("SEC_TYPE", "债券"), text("sec_name", "国债A")),
                        zipper("S2", START, END, text("SEC_TYPE", "债券")),
                        zipper("S3", START, END, text("SEC_TYPE", "股票"), text("sec_abbr", "股票C"))));
        when(tradeMapper.countTradesBySecIds(List.of("P1"), START, END, List.of("S1", "S2")))
                .thenReturn(2L);
        when(tradeMapper.findTradesBySecIds(List.of("P1"), START, END, List.of("S1", "S2"), 20, 0L))
                .thenReturn(List.of(trade("T1", "S1"), trade("T2", "S2")));

        PageResult<HoldingChangeTradeRowDto> page = service.getChangeTrades(
                List.of("P1"), START, END, "SEC_TYPE", "债券", 1, 20);

        assertEquals(2L, page.getTotal());
        assertEquals("T1", page.getItems().get(0).getTradeId());
        assertEquals("国债A", page.getItems().get(0).getSecName());
        assertEquals("稳健一号", page.getItems().get(0).getPortName());
        assertEquals("S2", page.getItems().get(1).getSecName());
        verify(tradeMapper).findTradesBySecIds(List.of("P1"), START, END, List.of("S1", "S2"), 20, 0L);
        verify(projector).projectAssetZipper(anyList(), eq(List.of("S1", "S2", "S3")), eq(START), eq(END));
    }

    @Test
    void currencyTradesQueryByCurrencyAndLookupPageSecNames() {
        when(tradeMapper.countTradesByCurrency(List.of("P1"), START, END, "CNY", false)).thenReturn(11L);
        when(tradeMapper.findTradesByCurrency(List.of("P1"), START, END, "CNY", false, 10, 10L))
                .thenReturn(List.of(trade("T9", "S9")));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S9")), eq(START), eq(END)))
                .thenReturn(List.of(zipper("S9", START, END, text("sec_name", "债券X"))));

        PageResult<HoldingChangeTradeRowDto> page = service.getChangeTrades(
                List.of("P1"), START, END, "CURRENCY", "CNY", 2, 10);

        assertEquals(11L, page.getTotal());
        assertEquals(2, page.getPage());
        assertEquals(10, page.getSize());
        assertEquals("债券X", page.getItems().get(0).getSecName());
        verify(tradeMapper).countTradesByCurrency(List.of("P1"), START, END, "CNY", false);
        verify(projector).projectAssetZipper(anyList(), eq(List.of("S9")), eq(START), eq(END));
    }

    @Test
    void guardsRejectOversizedRangeBatchPagingBlankCategoryAndForbidden() {
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChanges(
                List.of("P1"), START, START.plusDays(400), "DIRECT", "SEC_TYPE"));
        List<String> twentyOne = IntStream.rangeClosed(1, 21).mapToObj(i -> "P" + i).toList();
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChanges(
                twentyOne, START, END, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChanges(
                List.of("P1"), END, START, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChangeTrades(
                List.of("P1"), START, END, "SEC_TYPE", " ", 1, 20));
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChangeTrades(
                List.of("P1"), START, END, "SEC_TYPE", "债券", 0, 20));
        assertError(ErrorCode.BAD_REQUEST, () -> service.getChangeTrades(
                List.of("P1"), START, END, "SEC_TYPE", "债券", 1, 201));
        verifyNoInteractions(holdingMapper, tradeMapper, projector);

        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));
        assertError(ErrorCode.FORBIDDEN, () -> service.getChanges(
                List.of("P-DENIED"), START, END, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.FORBIDDEN, () -> service.getChangeTrades(
                List.of("P-DENIED"), START, END, "SEC_TYPE", "债券", 1, 20));
        verifyNoInteractions(holdingMapper, tradeMapper, projector);
    }

    @Test
    void tradeMapperXmlCarriesFixedFiltersPagingOrderAndColumns() throws Exception {
        String xml = Files.readString(Path.of("src", "main", "resources", "mapper", "ck",
                "holding", "HoldingTradeCkMapper.xml"));
        for (String token : List.of("_sign = 1", "TRAN_SIDE LIKE 'T%'",
                "SEC_ID IS NOT NULL AND SEC_ID != ''",
                "IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y')",
                "TRAN_DATE BETWEEN #{startDate} AND #{endDate}",
                "ORDER BY TRAN_DATE DESC, TRADE_ID DESC", "LIMIT #{limit} OFFSET #{offset}",
                "TRADE_MARKET", "SETTLE_DATE", "NET_PRICE", "COUNTER_PARTY")) {
            assertTrue(xml.contains(token), "missing SQL token: " + token);
        }
    }

    @Test
    void controllerExposesChangesAndChangeTradesRoutes() throws Exception {
        when(holdingMapper.findHoldings(List.of("P1"), START, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(item("S1", "交易性", "100")));
        when(holdingMapper.findHoldings(List.of("P1"), END, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(item("S2", "债权投资", "250")));
        when(tradeMapper.findHoldingSecIdsByAccountClass(List.of("P1"), START, END, "交易性", false))
                .thenReturn(List.of("S1"));
        when(tradeMapper.countTradesBySecIds(List.of("P1"), START, END, List.of("S1"))).thenReturn(1L);
        when(tradeMapper.findTradesBySecIds(List.of("P1"), START, END,
                List.of("S1"), 20, 0L)).thenReturn(List.of(trade("T1", "S1")));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END)))
                .thenReturn(List.of(zipper("S1", START, END, text("sec_name", "债券Z"))));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new HoldingController(mock(HoldingService.class), service,
                                mock(HoldingExportService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(get("/api/analytics/holding/changes")
                        .param("portIds", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("dimension", "ACCOUNT_CLASS_TYPE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMvChange").value(150))
                .andExpect(jsonPath("$.data.items[0].category").value("债权投资"));
        mockMvc.perform(get("/api/analytics/holding/change-trades")
                        .param("portIds", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("dimension", "ACCOUNT_CLASS_TYPE")
                        .param("category", "交易性").param("page", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].secName").value("债券Z"));
    }

    private static void assertError(ErrorCode expected,
                                    org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(expected, ex.getErrorCode());
    }

    private static HoldingItemDto item(String secId, String accountClassType, String mv) {
        HoldingItemDto dto = new HoldingItemDto();
        dto.setPortId("P1"); dto.setSecId(secId); dto.setAccountClassType(accountClassType);
        dto.setFullMv(new BigDecimal(mv));
        return dto;
    }

    private static HoldingChangeTradeRowDto trade(String tradeId, String secId) {
        HoldingChangeTradeRowDto row = new HoldingChangeTradeRowDto();
        row.setTradeId(tradeId); row.setPortId("P1"); row.setSecId(secId);
        row.setTranDate(D1); row.setTranSide("T1");
        row.setLongAmount(new BigDecimal("1000"));
        return row;
    }

    private static AssetZipperRow zipper(String secId, LocalDate startDate, LocalDate endDate,
                                         MetricValueItem... items) {
        return new AssetZipperRow(secId, startDate, endDate, List.of(items));
    }

    private static MetricValueItem text(String code, String value) {
        return new MetricValueItem(code, null, value);
    }

    private static PortfolioItemDto portfolio(String portId, String portName) {
        PortfolioItemDto item = new PortfolioItemDto();
        item.setPortId(portId); item.setPortName(portName);
        return item;
    }
}
