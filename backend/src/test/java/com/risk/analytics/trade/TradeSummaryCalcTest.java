package com.risk.analytics.trade;

import com.risk.analytics.trade.dto.TradeAggRowDto;
import com.risk.analytics.trade.dto.TradeDailyAggDto;
import com.risk.analytics.trade.dto.TradeDailyPointDto;
import com.risk.analytics.trade.dto.TradeDistSliceDto;
import com.risk.analytics.trade.service.TradeSummaryCalc;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 3E Task 2 纯计算单测：Top-10「其他」归并、占比归一化与内存分类合并（T3E-2-1）。
 */
class TradeSummaryCalcTest {

    @Test
    void twelveCounterPartiesReturnsTop10PlusOthersAndRatiosSumToOne() {
        List<TradeAggRowDto> rows = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            rows.add(agg("CP" + i, i, BigDecimal.valueOf(100L * i), BigDecimal.TEN));
        }

        List<TradeDistSliceDto> slices = TradeSummaryCalc.distribute(rows, Map.of());

        assertEquals(11, slices.size());
        assertEquals("CP12", slices.get(0).category());
        assertEquals(12, slices.get(0).tradeCount());
        assertEquals(new BigDecimal("1200"), slices.get(0).totalAmount());
        assertEquals("其他", slices.get(10).category());
        assertEquals(3, slices.get(10).tradeCount());
        assertEquals(new BigDecimal("300"), slices.get(10).totalAmount());
        BigDecimal ratioSum = slices.stream().map(TradeDistSliceDto::amountRatio)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, BigDecimal.ONE.compareTo(ratioSum));
        assertEquals(new BigDecimal("0.038460"), slices.get(10).amountRatio());
        BigDecimal topRatio = BigDecimal.valueOf(1200).divide(BigDecimal.valueOf(7800), 6,
                java.math.RoundingMode.HALF_UP);
        assertEquals(topRatio, slices.get(0).amountRatio());
    }

    @Test
    void blankOrNullCategoriesMergeIntoUnclassified() {
        List<TradeAggRowDto> rows = List.of(
                agg(null, 2, new BigDecimal("100"), BigDecimal.ONE),
                agg("  ", 3, new BigDecimal("50"), BigDecimal.ONE));

        List<TradeDistSliceDto> slices = TradeSummaryCalc.distribute(rows, Map.of());

        assertEquals(1, slices.size());
        assertEquals("未分类", slices.get(0).category());
        assertEquals(5, slices.get(0).tradeCount());
        assertEquals(0, BigDecimal.ONE.compareTo(slices.get(0).amountRatio()));
    }

    @Test
    void distributeWithoutOthersAdjustsResidualOnFirstSlice() {
        List<TradeAggRowDto> rows = List.of(
                agg("A", 1, new BigDecimal("100"), BigDecimal.ZERO),
                agg("B", 1, new BigDecimal("100"), BigDecimal.ZERO),
                agg("C", 1, new BigDecimal("1"), BigDecimal.ZERO));

        List<TradeDistSliceDto> slices = TradeSummaryCalc.distribute(rows, Map.of());

        assertEquals(3, slices.size());
        BigDecimal ratioSum = slices.stream().map(TradeDistSliceDto::amountRatio)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, BigDecimal.ONE.compareTo(ratioSum));
    }

    @Test
    void secCategoryOverridesMergeSecIdRowsInMemory() {
        List<TradeAggRowDto> rows = List.of(
                agg("S1", 3, new BigDecimal("300"), BigDecimal.ONE),
                agg("S2", 1, new BigDecimal("100"), BigDecimal.ONE));
        Map<String, String> overrides = Map.of("S1", "债券", "S2", TradeSummaryCalc.UNCLASSIFIED);

        List<TradeDistSliceDto> slices = TradeSummaryCalc.distribute(rows, overrides);

        assertEquals(2, slices.size());
        assertEquals("债券", slices.get(0).category());
        assertEquals(3, slices.get(0).tradeCount());
        assertEquals("未分类", slices.get(1).category());
        assertEquals(1, slices.get(1).tradeCount());
    }

    @Test
    void secCategoryIndexPicksLatestZipperRowAndDefaultsUnclassified() {
        LocalDate d1 = LocalDate.of(2026, 1, 1);
        LocalDate d2 = LocalDate.of(2026, 2, 1);
        List<AssetZipperRow> zipperRows = List.of(
                new AssetZipperRow("S1", d1, d1.plusMonths(1),
                        List.of(new MetricValueItem("sec_type", null, "股票"))),
                new AssetZipperRow("S1", d2, d2.plusYears(1),
                        List.of(new MetricValueItem("sec_type", null, "债券"))));

        Map<String, String> index = TradeSummaryCalc.secCategoryIndex(zipperRows, "sec_type");

        assertEquals("债券", index.get("S1"));
        assertEquals("未分类", TradeSummaryCalc.secCategoryIndex(
                List.of(new AssetZipperRow("S2", d1, d2,
                        List.of(new MetricValueItem("sec_type", null, " ")))), "sec_type").get("S2"));
    }

    @Test
    void dailySeriesSortsAscendingAndSkipsInvalidRows() {
        TradeDailyAggDto later = daily(LocalDate.of(2026, 1, 3), 2, "200.50");
        TradeDailyAggDto invalid = daily(null, 9, "999");
        TradeDailyAggDto first = daily(LocalDate.of(2026, 1, 1), 1, "100.00");

        List<TradeDailyPointDto> points = TradeSummaryCalc.dailySeries(List.of(later, invalid, first));

        assertEquals(2, points.size());
        assertEquals(LocalDate.of(2026, 1, 1), points.get(0).tranDate());
        assertEquals(LocalDate.of(2026, 1, 3), points.get(1).tranDate());
        assertEquals(new BigDecimal("200.50"), points.get(1).totalAmount());
    }

    @Test
    void emptyOrNullInputReturnsEmptyCollections() {
        assertTrue(TradeSummaryCalc.distribute(null, Map.of()).isEmpty());
        assertTrue(TradeSummaryCalc.distribute(List.of(), Map.of()).isEmpty());
        assertTrue(TradeSummaryCalc.dailySeries(null).isEmpty());
    }

    private static TradeAggRowDto agg(String category, long tradeCount, BigDecimal amount, BigDecimal fee) {
        TradeAggRowDto row = new TradeAggRowDto();
        row.setCategory(category);
        row.setTradeCount(tradeCount);
        row.setTotalAmount(amount);
        row.setTotalFee(fee);
        return row;
    }

    private static TradeDailyAggDto daily(LocalDate tranDate, long tradeCount, String amount) {
        TradeDailyAggDto row = new TradeDailyAggDto();
        row.setTranDate(tranDate);
        row.setTradeCount(tradeCount);
        row.setTotalAmount(new BigDecimal(amount));
        return row;
    }
}
