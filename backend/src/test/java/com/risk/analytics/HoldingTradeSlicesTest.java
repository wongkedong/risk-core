package com.risk.analytics;

import com.risk.analytics.holding.controller.HoldingController;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.analytics.trade.controller.TradeController;
import com.risk.analytics.trade.dto.TradeItemDto;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.analytics.trade.service.TradeService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * holding / trade 垂直切片回归单测（从 AnalyticsSlicesTest 拆分以保持单文件 300 行以内）。
 */
class HoldingTradeSlicesTest {

    private PortfolioAccessPolicy accessPolicy;
    private HoldingCkMapper holdingMapper;
    private TradeCkMapper tradeMapper;
    private HoldingService holdingService;
    private TradeService tradeService;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        holdingMapper = mock(HoldingCkMapper.class);
        tradeMapper = mock(TradeCkMapper.class);
        holdingService = new HoldingService(holdingMapper, accessPolicy);
        tradeService = new TradeService(tradeMapper, accessPolicy);
    }

    @Test
    void holdingPenetrateTypesChecksAccessBeforeQuery() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        when(holdingMapper.findPenetrateTypes("P1", date)).thenReturn(List.of("PENETRATE_A", "PENETRATE_B"));

        List<String> types = holdingService.getPenetrateTypes("P1", date);

        assertEquals(List.of("PENETRATE_A", "PENETRATE_B"), types);
        InOrder order = inOrder(accessPolicy, holdingMapper);
        order.verify(accessPolicy).assertReadable("P1");
        order.verify(holdingMapper).findPenetrateTypes("P1", date);
    }

    @Test
    void holdingDetailSupportsOptionalPenetrateType() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        when(holdingMapper.findHoldings("P1", date, null)).thenReturn(List.of(holding("S1")));
        when(holdingMapper.findHoldings("P1", date, "DIRECT")).thenReturn(List.of(holding("S2")));

        assertEquals("S1", holdingService.getHoldings("P1", date, null).get(0).getSecId());
        assertEquals("S2", holdingService.getHoldings("P1", date, " DIRECT ").get(0).getSecId());
        verify(holdingMapper).findHoldings("P1", date, null);
        verify(holdingMapper).findHoldings("P1", date, "DIRECT");
    }

    @Test
    void holdingRejectsNullBizDate() {
        BizException ex = assertThrows(BizException.class,
                () -> holdingService.getHoldings("P1", null, null));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verifyNoInteractions(holdingMapper);
    }

    @Test
    void tradeRejectsOversizedRangeAndInvalidPaging() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate endTooFar = LocalDate.of(2027, 1, 3);
        LocalDate endExact = LocalDate.of(2027, 1, 2);

        assertBadRequest(() -> tradeService.getTrades("P1", start, endTooFar, 1, 50));
        assertBadRequest(() -> tradeService.getTrades("P1", endExact, start, 1, 50));
        assertBadRequest(() -> tradeService.getTrades("P1", start, endExact, 0, 50));
        assertBadRequest(() -> tradeService.getTrades("P1", start, endExact, 1, 0));
        assertBadRequest(() -> tradeService.getTrades("P1", start, endExact, 1, 201));
        verifyNoInteractions(tradeMapper);
    }

    @Test
    void tradeReturnsPageResultWithOffset() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 3, 31);
        when(tradeMapper.countTrades("P1", start, end)).thenReturn(120L);
        when(tradeMapper.findTrades("P1", start, end, 50, 50L)).thenReturn(List.of(trade("T1"), trade("T2")));

        PageResult<TradeItemDto> result = tradeService.getTrades("P1", start, end, 2, 50);

        assertEquals(2, result.getItems().size());
        assertEquals(2, result.getPage());
        assertEquals(50, result.getSize());
        assertEquals(120L, result.getTotal());
        verify(accessPolicy).assertReadable("P1");
        verify(tradeMapper).findTrades("P1", start, end, 50, 50L);
    }

    @Test
    void tradeEmptyItemsReturnsEmptyPage() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        when(tradeMapper.countTrades("P1", start, end)).thenReturn(0L);
        when(tradeMapper.findTrades("P1", start, end, 20, 0L)).thenReturn(null);

        PageResult<TradeItemDto> result = tradeService.getTrades("P1", start, end, 1, 20);

        assertTrue(result.getItems().isEmpty());
        assertEquals(0L, result.getTotal());
    }

    @Test
    void controllersExposeHoldingAndTradeRoutes() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 31);
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        when(holdingMapper.findPenetrateTypes("P1", date)).thenReturn(List.of("PENETRATE_A"));
        when(tradeMapper.countTrades("P1", start, end)).thenReturn(1L);
        when(tradeMapper.findTrades("P1", start, end, 20, 0L)).thenReturn(List.of(trade("T1")));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new HoldingController(holdingService), new TradeController(tradeService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(get("/api/analytics/holdings/penetrate-types")
                        .param("portId", "P1").param("bizDate", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("PENETRATE_A"));
        mockMvc.perform(get("/api/analytics/trades")
                        .param("portId", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("page", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].tradeId").value("T1"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    private static HoldingItemDto holding(String secId) {
        HoldingItemDto item = new HoldingItemDto();
        item.setPortId("P1");
        item.setSecId(secId);
        item.setFullMv(new BigDecimal("1000.0000"));
        return item;
    }

    private static TradeItemDto trade(String tradeId) {
        TradeItemDto item = new TradeItemDto();
        item.setTradeId(tradeId);
        item.setPortId("P1");
        item.setLongAmount(new BigDecimal("500.0000"));
        return item;
    }
}
