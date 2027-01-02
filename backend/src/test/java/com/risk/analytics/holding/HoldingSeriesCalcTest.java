package com.risk.analytics.holding;

import com.risk.analytics.holding.controller.HoldingController;
import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingSeriesDailyRow;
import com.risk.analytics.holding.dto.HoldingSeriesDto;
import com.risk.analytics.holding.dto.HoldingSeriesItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.service.HoldingChangeService;
import com.risk.analytics.holding.service.HoldingExportService;
import com.risk.analytics.holding.service.HoldingSeriesCalc;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Phase 3D Task 1 单测：持仓时序 Top-10 归并、占比归一化、空数据短路与防守护栏。
 */
class HoldingSeriesCalcTest {

    private static final LocalDate D1 = LocalDate.of(2026, 1, 2);
    private static final LocalDate D2 = LocalDate.of(2026, 1, 3);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);

    private PortfolioAccessPolicy accessPolicy;
    private HoldingCkMapper holdingMapper;
    private CkMetricProjector projector;
    private HoldingService holdingService;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        holdingMapper = mock(HoldingCkMapper.class);
        projector = mock(CkMetricProjector.class);
        holdingService = new HoldingService(holdingMapper, projector, accessPolicy,
                mock(MetricTemplateService.class), mock(MetaService.class));
    }

    @Test
    void topTenMergeKeepsTenCategoriesAndAggregatesOthersIntoOther() {
        List<HoldingSeriesDailyRow> rows = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            rows.add(accountRow(D1, "C" + i, i <= 10 ? "100" : "50"));
            rows.add(accountRow(D2, "C" + i, String.valueOf((13 - i) * 100)));
        }

        HoldingSeriesDto dto = HoldingSeriesCalc.aggregate(rows, START, END,
                PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE, List.of());

        assertEquals(List.of(D1, D2), dto.dates());
        assertEquals(11, dto.series().size());
        List<String> categories = dto.series().stream().map(HoldingSeriesItemDto::category).toList();
        assertEquals(List.of("C1", "C2", "C3", "C4", "C5", "C6", "C7", "C8", "C9", "C10", "其他"),
                categories);
        assertEquals(new BigDecimal("1100"), dto.totalMvValues().get(0));
        assertEquals(new BigDecimal("7800"), dto.totalMvValues().get(1));
        HoldingSeriesItemDto top = dto.series().get(0);
        assertEquals(new BigDecimal("100"), top.mvValues().get(0));
        assertEquals(new BigDecimal("1200"), top.mvValues().get(1));
        HoldingSeriesItemDto other = dto.series().get(10);
        assertEquals(new BigDecimal("100"), other.mvValues().get(0));
        assertEquals(new BigDecimal("300"), other.mvValues().get(1));
        assertEquals(new BigDecimal("0.090909"), top.ratioValues().get(0));
        for (int d = 0; d < dto.dates().size(); d++) {
            BigDecimal ratioSum = BigDecimal.ZERO;
            for (HoldingSeriesItemDto item : dto.series()) {
                assertEquals(6, item.ratioValues().get(d).scale());
                ratioSum = ratioSum.add(item.ratioValues().get(d));
            }
            assertEquals(0, ratioSum.compareTo(BigDecimal.ONE), "daily ratio sum must equal 1");
        }
    }

    @Test
    void ratiosNormalizeAndZeroTotalDayYieldsZeroRatios() {
        List<HoldingSeriesDailyRow> rows = List.of(
                accountRow(D1, "交易性", "60"),
                accountRow(D1, "债权投资", "40"),
                accountRow(D2, "交易性", "0"),
                accountRow(D2, "债权投资", "0"));

        HoldingSeriesDto dto = HoldingSeriesCalc.aggregate(rows, START, END,
                PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE, List.of());

        assertEquals(new BigDecimal("0.600000"), dto.series().get(0).ratioValues().get(0));
        assertEquals(new BigDecimal("0.400000"), dto.series().get(1).ratioValues().get(0));
        assertEquals(0, dto.series().get(0).ratioValues().get(1).signum());
        assertEquals(0, dto.series().get(1).ratioValues().get(1).signum());
        assertEquals(0, dto.totalMvValues().get(1).signum());
    }

    @Test
    void rankingFallsBackToCumulativeMvWhenLastDayIsAllZero() {
        List<HoldingSeriesDailyRow> rows = List.of(
                accountRow(D1, "甲", "100"),
                accountRow(D1, "乙", "300"),
                accountRow(D2, "甲", "0"),
                accountRow(D2, "乙", "0"));

        HoldingSeriesDto dto = HoldingSeriesCalc.aggregate(rows, START, END,
                PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE, List.of());

        assertEquals("乙", dto.series().get(0).category());
        assertEquals("甲", dto.series().get(1).category());
    }

    @Test
    void emptyAndNullInputsShortCircuit() {
        HoldingSeriesDto empty = HoldingSeriesCalc.aggregate(List.of(), START, END,
                PenetrationMode.FULL, AllocationDimension.SEC_TYPE, List.of());
        assertTrue(empty.dates().isEmpty());
        assertTrue(empty.totalMvValues().isEmpty());
        assertTrue(empty.series().isEmpty());
        assertEquals("FULL", empty.penetrationMode());
        assertEquals("SEC_TYPE", empty.dimension());
        assertEquals(START, empty.startDate());
        assertEquals(END, empty.endDate());

        HoldingSeriesDto fromNull = HoldingSeriesCalc.aggregate(null, START, END,
                PenetrationMode.DIRECT, AllocationDimension.CURRENCY, null);
        assertTrue(fromNull.series().isEmpty());
    }

    @Test
    void assetDimensionMatchesZipperPerDayAndFallsBackToUnclassified() {
        List<AssetZipperRow> zippers = List.of(
                new AssetZipperRow("S1", D1, D1, List.of(new MetricValueItem("SEC_TYPE", null, "债券"))),
                new AssetZipperRow("S1", D2, D2, List.of(new MetricValueItem("SEC_TYPE", null, "基金"))),
                new AssetZipperRow("S2", D1, D2, List.of(new MetricValueItem("SEC_TYPE", null, "债券"))));
        List<HoldingSeriesDailyRow> rows = List.of(
                assetRow(D1, "S1", "100"), assetRow(D2, "S1", "200"),
                assetRow(D1, "S2", "300"), assetRow(D1, "S3", "400"));

        HoldingSeriesDto dto = HoldingSeriesCalc.aggregate(rows, START, END,
                PenetrationMode.DIRECT, AllocationDimension.SEC_TYPE, zippers);

        assertEquals(3, dto.series().size());
        HoldingSeriesItemDto fund = dto.series().get(0);
        assertEquals("基金", fund.category());
        assertEquals(0, fund.mvValues().get(0).signum());
        assertEquals(new BigDecimal("200"), fund.mvValues().get(1));
        HoldingSeriesItemDto bonds = dto.series().get(1);
        assertEquals("债券", bonds.category());
        assertEquals(new BigDecimal("400"), bonds.mvValues().get(0));
        HoldingSeriesItemDto unclassified = dto.series().get(2);
        assertEquals(HoldingSeriesCalc.UNCLASSIFIED, unclassified.category());
        assertEquals(new BigDecimal("400"), unclassified.mvValues().get(0));
    }

    @Test
    void currencyDimensionDoesNotQueryAssetZipper() throws Exception {
        when(holdingMapper.selectDailyMvForSeries(List.of("P1"), START, END,
                PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(assetRow(D1, "S1", "0"), currencyRow(D1, "CNY", "600"),
                        currencyRow(D1, "USD", "400")));

        HoldingSeriesDto dto = holdingService.getHoldingSeries(
                List.of("P1"), START, END, "DIRECT", "CURRENCY");

        assertEquals(List.of(D1), dto.dates());
        assertEquals(2, dto.series().size());
        assertEquals("CNY", dto.series().get(0).category());
        assertEquals(new BigDecimal("0.600000"), dto.series().get(0).ratioValues().get(0));
        verifyNoInteractions(projector);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new HoldingController(holdingService, mock(HoldingChangeService.class),
                                mock(HoldingExportService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mockMvc.perform(get("/api/analytics/holding/series")
                        .param("portIds", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("dimension", "CURRENCY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dates.length()").value(1))
                .andExpect(jsonPath("$.data.series.length()").value(2))
                .andExpect(jsonPath("$.data.series[0].category").value("CNY"));
    }

    @Test
    void assetDimensionLoadsZipperForDistinctSecIds() {
        when(holdingMapper.selectDailyMvForSeries(List.of("P1"), START, END,
                PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(assetRow(D1, "S1", "500")));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END)))
                .thenReturn(List.of(new AssetZipperRow("S1", D1, D1,
                        List.of(new MetricValueItem("SEC_TYPE", null, "债券")))));

        HoldingSeriesDto dto = holdingService.getHoldingSeries(
                List.of("P1"), START, END, "DIRECT", "SEC_TYPE");

        assertEquals(1, dto.series().size());
        assertEquals("债券", dto.series().get(0).category());
        verify(projector).projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END));
    }

    @Test
    void seriesRejectsOversizedRangeBatchAndForbiddenPorts() {
        LocalDate tooFar = START.plusDays(400);
        assertError(ErrorCode.BAD_REQUEST, () -> holdingService.getHoldingSeries(
                List.of("P1"), START, tooFar, "DIRECT", "SEC_TYPE"));
        List<String> twentyOne = IntStream.rangeClosed(1, 21).mapToObj(i -> "P" + i).toList();
        assertError(ErrorCode.BAD_REQUEST, () -> holdingService.getHoldingSeries(
                twentyOne, START, END, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.BAD_REQUEST, () -> holdingService.getHoldingSeries(
                List.of("P1"), END, START, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.BAD_REQUEST, () -> holdingService.getHoldingSeries(
                List.of("P1"), null, END, "DIRECT", "SEC_TYPE"));
        verifyNoInteractions(holdingMapper, projector);

        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));
        assertError(ErrorCode.FORBIDDEN, () -> holdingService.getHoldingSeries(
                List.of("P-DENIED"), START, END, "DIRECT", "SEC_TYPE"));
        verifyNoInteractions(holdingMapper, projector);

        LocalDate exact366 = START.plusDays(366);
        when(holdingMapper.selectDailyMvForSeries(List.of("P1"), START, exact366,
                PenetrationMode.DIRECT.penetrateTypes())).thenReturn(List.of());
        HoldingSeriesDto dto = holdingService.getHoldingSeries(
                List.of("P1"), START, exact366, "DIRECT", "CURRENCY");
        assertTrue(dto.dates().isEmpty());
        verify(projector, never()).projectAssetZipper(anyList(), anyList(), any(), any());
    }

    private static void assertError(ErrorCode expected,
                                    org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(expected, ex.getErrorCode());
    }

    private static HoldingSeriesDailyRow accountRow(LocalDate date, String accountClassType, String mv) {
        HoldingSeriesDailyRow row = new HoldingSeriesDailyRow();
        row.setBizDate(date);
        row.setSecId("S-" + accountClassType);
        row.setAccountClassType(accountClassType);
        row.setCurrency("CNY");
        row.setFullMv(new BigDecimal(mv));
        return row;
    }

    private static HoldingSeriesDailyRow currencyRow(LocalDate date, String currency, String mv) {
        HoldingSeriesDailyRow row = new HoldingSeriesDailyRow();
        row.setBizDate(date);
        row.setSecId("S-" + currency);
        row.setAccountClassType("交易性");
        row.setCurrency(currency);
        row.setFullMv(new BigDecimal(mv));
        return row;
    }

    private static HoldingSeriesDailyRow assetRow(LocalDate date, String secId, String mv) {
        HoldingSeriesDailyRow row = new HoldingSeriesDailyRow();
        row.setBizDate(date);
        row.setSecId(secId);
        row.setAccountClassType("交易性");
        row.setCurrency("CNY");
        row.setFullMv(new BigDecimal(mv));
        return row;
    }
}
