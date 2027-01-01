package com.risk.analytics.holding;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingChangeDto;
import com.risk.analytics.holding.dto.HoldingChangeItemDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.service.HoldingChangeCalc;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 3D Task 2 纯计算单测：双截面 Diff 精度、除零保护与排序。
 */
class HoldingChangeCalcTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);

    @Test
    void diffOutputsAddedAndClearedCategoriesSortedByAbsChange() {
        HoldingChangeDto dto = HoldingChangeCalc.diff(
                List.of(item("S1", "交易性", "100")), List.of(item("S2", "债权投资", "250")),
                START, END, PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE,
                Map.of(), Map.of());

        assertEquals(new BigDecimal("100"), dto.totalStartMv());
        assertEquals(new BigDecimal("250"), dto.totalEndMv());
        assertEquals(new BigDecimal("150"), dto.totalMvChange());
        assertEquals(2, dto.items().size());
        HoldingChangeItemDto added = dto.items().get(0);
        assertEquals("债权投资", added.category());
        assertEquals(new BigDecimal("0.000000"), added.startRatio());
        assertEquals(new BigDecimal("1.000000"), added.endRatio());
        assertEquals(new BigDecimal("250"), added.mvChange());
        assertNull(added.mvChangePct());
        assertEquals(new BigDecimal("1.000000"), added.ratioChange());
        HoldingChangeItemDto cleared = dto.items().get(1);
        assertEquals("交易性", cleared.category());
        assertEquals(new BigDecimal("-100"), cleared.mvChange());
        assertEquals(new BigDecimal("-1.000000"), cleared.mvChangePct());
        assertEquals(new BigDecimal("-1.000000"), cleared.ratioChange());
    }

    @Test
    void diffComputesRatiosPctAndHandlesEmptyOrZeroInputs() {
        HoldingChangeDto dto = HoldingChangeCalc.diff(
                List.of(item("S1", "A", "300"), item("S2", "B", "100")),
                List.of(item("S1", "A", "200"), item("S2", "B", "300")),
                START, END, PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE,
                Map.of(), Map.of());

        HoldingChangeItemDto first = dto.items().get(0);
        assertEquals("B", first.category());
        assertEquals(new BigDecimal("200"), first.mvChange());
        assertEquals(new BigDecimal("2.000000"), first.mvChangePct());
        assertEquals(new BigDecimal("0.250000"), first.startRatio());
        assertEquals(new BigDecimal("0.600000"), first.endRatio());
        assertEquals(new BigDecimal("0.350000"), first.ratioChange());
        HoldingChangeItemDto second = dto.items().get(1);
        assertEquals("A", second.category());
        assertEquals(new BigDecimal("-100"), second.mvChange());
        assertEquals(new BigDecimal("-0.333333"), second.mvChangePct());
        assertEquals(new BigDecimal("0.750000"), second.startRatio());
        assertEquals(new BigDecimal("0.400000"), second.endRatio());
        assertEquals(new BigDecimal("-0.350000"), second.ratioChange());

        HoldingChangeDto empty = HoldingChangeCalc.diff(null, null, START, END,
                PenetrationMode.DIRECT, AllocationDimension.CURRENCY, null, null);
        assertEquals(0, empty.totalStartMv().signum());
        assertTrue(empty.items().isEmpty());

        HoldingChangeDto zero = HoldingChangeCalc.diff(
                List.of(item("S1", " ", "0")), List.of(), START, END,
                PenetrationMode.DIRECT, AllocationDimension.ACCOUNT_CLASS_TYPE, Map.of(), Map.of());
        assertEquals("未分类", zero.items().get(0).category());
        assertEquals(new BigDecimal("0.000000"), zero.items().get(0).startRatio());
        assertNull(zero.items().get(0).mvChangePct());
    }

    @Test
    void matchSecIdsAndSecNameIndexUseLatestZipperRow() {
        List<AssetZipperRow> zippers = List.of(
                zipper("S1", START, START, text("SEC_TYPE", "股票"), text("sec_name", "旧名")),
                zipper("S1", END, END, text("SEC_TYPE", "债券"), text("sec_abbr", "新简称")),
                zipper("S2", START, END, text("SEC_TYPE", "债券")),
                zipper("S3", START, END, text("SEC_TYPE", "基金"), text("sec_name", "基金C")));

        List<String> matched = HoldingChangeCalc.matchSecIdsByCategory(
                List.of("S1", "S2", "S3", "S4"), zippers, "SEC_TYPE", "债券");
        assertEquals(List.of("S1", "S2"), matched);
        assertEquals(List.of("S4"), HoldingChangeCalc.matchSecIdsByCategory(
                List.of("S4"), zippers, "SEC_TYPE", "未分类"));

        Map<String, String> names = HoldingChangeCalc.secNameIndex(zippers);
        assertEquals("新简称", names.get("S1"));
        assertEquals("基金C", names.get("S3"));
        assertNull(names.get("S2"));
    }

    private static HoldingItemDto item(String secId, String accountClassType, String mv) {
        HoldingItemDto dto = new HoldingItemDto();
        dto.setPortId("P1");
        dto.setSecId(secId);
        dto.setAccountClassType(accountClassType);
        dto.setFullMv(new BigDecimal(mv));
        return dto;
    }

    private static AssetZipperRow zipper(String secId, LocalDate startDate, LocalDate endDate,
                                         MetricValueItem... items) {
        return new AssetZipperRow(secId, startDate, endDate, List.of(items));
    }

    private static MetricValueItem text(String code, String value) {
        return new MetricValueItem(code, null, value);
    }
}
