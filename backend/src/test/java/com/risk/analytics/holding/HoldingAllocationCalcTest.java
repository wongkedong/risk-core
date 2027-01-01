package com.risk.analytics.holding;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingAllocationDto;
import com.risk.analytics.holding.dto.HoldingDetailRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.HoldingNetAssetDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.service.HoldingAllocationCalc;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 3C Task 2 纯计算单测：四态穿透映射、分类聚合、拉链匹配与占比口径。
 */
class HoldingAllocationCalcTest {

    private static final LocalDate BIZ_DATE = LocalDate.of(2026, 1, 15);

    @Test
    void penetrationModesMapToExactPenetrateTypeCodes() {
        assertEquals(List.of("00", "01", "02"), PenetrationMode.DIRECT.penetrateTypes());
        assertEquals(List.of("00", "11", "02"), PenetrationMode.SELF_ONLY.penetrateTypes());
        assertEquals(List.of("00", "01", "12"), PenetrationMode.OUTSOURCED_ONLY.penetrateTypes());
        assertEquals(List.of("00", "11", "12"), PenetrationMode.FULL.penetrateTypes());
        assertEquals(PenetrationMode.DIRECT, PenetrationMode.parse(null));
        assertEquals(PenetrationMode.FULL, PenetrationMode.parse(" full "));
        assertThrows(RuntimeException.class, () -> PenetrationMode.parse("UNKNOWN"));
    }

    @Test
    void allocationDimensionsBindSourceTableAndDefaultToSecType() {
        assertTrue(AllocationDimension.SEC_TYPE.usesAssetTable());
        assertTrue(AllocationDimension.INDUSTRY_SW.usesAssetTable());
        assertEquals(false, AllocationDimension.ACCOUNT_CLASS_TYPE.usesAssetTable());
        assertEquals("CURRENCY", AllocationDimension.CURRENCY.sourceColumn());
        assertEquals(AllocationDimension.SEC_TYPE, AllocationDimension.parse(""));
    }

    @Test
    void aggregateGroupsBlankCategoryAndComputesRatios() {
        HoldingItemDto first = holding("S1", "交易性", new BigDecimal("60"));
        HoldingItemDto second = holding("S2", "   ", new BigDecimal("40"));
        HoldingItemDto third = holding("S1", "交易性", new BigDecimal("20"));

        HoldingAllocationDto dto = HoldingAllocationCalc.aggregate(
                List.of(first, second, third), BIZ_DATE, PenetrationMode.DIRECT,
                AllocationDimension.ACCOUNT_CLASS_TYPE, Map.of());

        assertEquals(new BigDecimal("120"), dto.totalFullMv());
        assertEquals("DIRECT", dto.penetrationMode());
        assertEquals("ACCOUNT_CLASS_TYPE", dto.dimension());
        assertEquals(2, dto.slices().size());
        assertEquals("交易性", dto.slices().get(0).category());
        assertEquals(new BigDecimal("80"), dto.slices().get(0).fullMv());
        assertEquals(new BigDecimal("0.666667"), dto.slices().get(0).mvRatio());
        assertEquals(1L, dto.slices().get(0).holdingCount());
        assertEquals(HoldingAllocationCalc.UNCLASSIFIED, dto.slices().get(1).category());
        assertEquals(new BigDecimal("40"), dto.slices().get(1).fullMv());
        assertEquals(new BigDecimal("0.333333"), dto.slices().get(1).mvRatio());
        assertEquals(1L, dto.slices().get(1).holdingCount());
    }

    @Test
    void detailRowComputesMvRatioAndNavRatioWithNullGuard() {
        HoldingItemDto row = holding("S1", "交易性", new BigDecimal("100"));

        HoldingDetailRowDto withNav = HoldingAllocationCalc.toDetailRow(
                row, "稳健一号", "交易性", new BigDecimal("400"), new BigDecimal("500"));
        assertEquals(new BigDecimal("0.250000"), withNav.mvRatio());
        assertEquals(new BigDecimal("0.200000"), withNav.navRatio());

        HoldingDetailRowDto zeroNav = HoldingAllocationCalc.toDetailRow(
                row, "稳健一号", "交易性", new BigDecimal("400"), BigDecimal.ZERO);
        assertEquals(new BigDecimal("0.250000"), zeroNav.mvRatio());
        assertNull(zeroNav.navRatio());

        HoldingDetailRowDto nullNav = HoldingAllocationCalc.toDetailRow(
                row, "稳健一号", "交易性", new BigDecimal("400"), null);
        assertNull(nullNav.navRatio());
    }

    @Test
    void assetZipperMatchingRespectsValidityIntervalAndBlankFallback() {
        AssetZipperRow zipper = new AssetZipperRow("S1", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), List.of(new MetricValueItem("SEC_TYPE", null, "债券")));

        Map<String, String> inRange = HoldingAllocationCalc.assetCategoryIndex(
                List.of(zipper), BIZ_DATE, "SEC_TYPE");
        HoldingItemDto row = holding("S1", "交易性", new BigDecimal("100"));
        assertEquals("债券", HoldingAllocationCalc.categoryOf(
                row, AllocationDimension.SEC_TYPE, inRange));
        assertEquals(zipper, HoldingAllocationCalc.matchZipperRow(
                List.of(zipper), "S1", BIZ_DATE));

        Map<String, String> outRange = HoldingAllocationCalc.assetCategoryIndex(
                List.of(zipper), LocalDate.of(2026, 2, 1), "SEC_TYPE");
        assertTrue(outRange.isEmpty());
        assertEquals(HoldingAllocationCalc.UNCLASSIFIED, HoldingAllocationCalc.categoryOf(
                row, AllocationDimension.SEC_TYPE, outRange));
        assertNull(HoldingAllocationCalc.matchZipperRow(
                List.of(zipper), "S1", LocalDate.of(2026, 2, 1)));
    }

    @Test
    void netAssetIndexMapsByPortId() {
        HoldingNetAssetDto dto = new HoldingNetAssetDto();
        dto.setPortId("P1");
        dto.setNetAsset(new BigDecimal("1000"));
        Map<String, BigDecimal> index = HoldingAllocationCalc.indexNetAssets(List.of(dto));
        assertEquals(new BigDecimal("1000"), index.get("P1"));
    }

    private static HoldingItemDto holding(String secId, String accountClassType, BigDecimal fullMv) {
        HoldingItemDto dto = new HoldingItemDto();
        dto.setPortId("P1");
        dto.setValidDate(BIZ_DATE);
        dto.setSecId(secId);
        dto.setSecName("证券" + secId);
        dto.setAccountClassType(accountClassType);
        dto.setPenetrateType("00");
        dto.setHoldingAmount(BigDecimal.TEN);
        dto.setFullMv(fullMv);
        dto.setFullCost(fullMv);
        dto.setGainloss(BigDecimal.ZERO);
        dto.setCcy("CNY");
        return dto;
    }
}
