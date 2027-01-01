package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingChangeDto;
import com.risk.analytics.holding.dto.HoldingChangeItemDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 持仓变动纯计算类：双截面分类 Diff、精度保护与下钻分类/证券名称内存匹配。
 */
public final class HoldingChangeCalc {

    public static final String NAME_METRIC = "sec_name";
    public static final String ABBR_METRIC = "sec_abbr";
    private static final int SCALE = 6;
    private static final String ASSET_TABLE = "dwd_ast_info";
    private static final String GRAIN_ASSET = "ASSET";

    private HoldingChangeCalc() {
    }

    /** 期初/期末双截面按分类汇总并计算市值变动、变动幅度与占比变动，按变动绝对值降序。 */
    public static HoldingChangeDto diff(List<HoldingItemDto> startRows, List<HoldingItemDto> endRows,
                                        LocalDate startDate, LocalDate endDate,
                                        PenetrationMode mode, AllocationDimension dimension,
                                        Map<String, String> startCategories,
                                        Map<String, String> endCategories) {
        Map<String, BigDecimal> startByCategory = sumByCategory(startRows, dimension, startCategories);
        Map<String, BigDecimal> endByCategory = sumByCategory(endRows, dimension, endCategories);
        BigDecimal totalStart = total(startByCategory);
        BigDecimal totalEnd = total(endByCategory);
        Set<String> categories = new LinkedHashSet<>(startByCategory.keySet());
        categories.addAll(endByCategory.keySet());
        List<HoldingChangeItemDto> items = new ArrayList<>(categories.size());
        for (String category : categories) {
            BigDecimal startMv = startByCategory.getOrDefault(category, BigDecimal.ZERO);
            BigDecimal endMv = endByCategory.getOrDefault(category, BigDecimal.ZERO);
            BigDecimal startRatio = ratio(startMv, totalStart);
            BigDecimal endRatio = ratio(endMv, totalEnd);
            BigDecimal mvChange = endMv.subtract(startMv);
            BigDecimal mvChangePct = startMv.signum() == 0 ? null
                    : mvChange.divide(startMv, SCALE, RoundingMode.HALF_UP);
            BigDecimal ratioChange = endRatio.subtract(startRatio).setScale(SCALE, RoundingMode.HALF_UP);
            items.add(new HoldingChangeItemDto(category, startMv, startRatio, endMv, endRatio,
                    mvChange, mvChangePct, ratioChange));
        }
        items.sort(Comparator.comparing(
                        (HoldingChangeItemDto item) -> item.mvChange().abs(), Comparator.reverseOrder())
                .thenComparing(HoldingChangeItemDto::category));
        return new HoldingChangeDto(startDate, endDate,
                mode == null ? null : mode.name(), dimension == null ? null : dimension.name(),
                totalStart, totalEnd, totalEnd.subtract(totalStart), List.copyOf(items));
    }

    /** 内存筛选属于目标分类的 SEC_ID 集合（拉链取最新有效期行，缺失归「未分类」）。 */
    public static List<String> matchSecIdsByCategory(List<String> secIds, List<AssetZipperRow> zipperRows,
                                                     String metricCode, String category) {
        if (secIds == null || secIds.isEmpty()) {
            return List.of();
        }
        String target = normalize(category);
        Map<String, AssetZipperRow> latest = latestRows(zipperRows);
        Set<String> matched = new LinkedHashSet<>();
        for (String raw : secIds) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String secId = raw.trim();
            AssetZipperRow row = latest.get(secId);
            String value = row == null ? null : normalize(textValue(row.items(), metricCode));
            if (target.equals(value == null || value.isEmpty()
                    ? HoldingAllocationCalc.UNCLASSIFIED : value)) {
                matched.add(secId);
            }
        }
        return List.copyOf(matched);
    }

    /** 证券名称投影指标定义：优先 SEC_NAME，缺失回退 SEC_ABBR。 */
    public static List<MetricDefDto> nameMetricDefs() {
        return List.of(
                assetAttrDef(NAME_METRIC, "证券名称", "SEC_NAME"),
                assetAttrDef(ABBR_METRIC, "证券简称", "SEC_ABBR"));
    }

    /** 建立 secId -> 证券名称索引（最新拉链行，SEC_NAME 优先，其次 SEC_ABBR）。 */
    public static Map<String, String> secNameIndex(List<AssetZipperRow> zipperRows) {
        Map<String, String> names = new HashMap<>();
        for (Map.Entry<String, AssetZipperRow> entry : latestRows(zipperRows).entrySet()) {
            List<MetricValueItem> items = entry.getValue().items();
            String name = firstNonBlank(textValue(items, NAME_METRIC), textValue(items, ABBR_METRIC));
            if (name != null) {
                names.put(entry.getKey(), name.trim());
            }
        }
        return names;
    }

    private static Map<String, BigDecimal> sumByCategory(List<HoldingItemDto> rows,
                                                         AllocationDimension dimension,
                                                         Map<String, String> assetCategories) {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        if (rows == null) {
            return sums;
        }
        for (HoldingItemDto row : rows) {
            if (row == null) {
                continue;
            }
            String category = HoldingAllocationCalc.categoryOf(row, dimension, assetCategories);
            sums.merge(category, safe(row.getFullMv()), BigDecimal::add);
        }
        return sums;
    }

    private static BigDecimal total(Map<String, BigDecimal> byCategory) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal value : byCategory.values()) {
            total = total.add(safe(value));
        }
        return total;
    }

    private static BigDecimal ratio(BigDecimal value, BigDecimal total) {
        if (total == null || total.signum() == 0) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return safe(value).divide(total, SCALE, RoundingMode.HALF_UP);
    }

    private static Map<String, AssetZipperRow> latestRows(List<AssetZipperRow> rows) {
        Map<String, AssetZipperRow> latest = new HashMap<>();
        if (rows == null) {
            return latest;
        }
        for (AssetZipperRow row : rows) {
            if (row == null || row.secId() == null || row.secId().isBlank()) {
                continue;
            }
            String secId = row.secId().trim();
            AssetZipperRow current = latest.get(secId);
            if (current == null || isLater(row, current)) {
                latest.put(secId, row);
            }
        }
        return latest;
    }

    private static boolean isLater(AssetZipperRow candidate, AssetZipperRow current) {
        LocalDate start = candidate.startDate();
        LocalDate currentStart = current.startDate();
        if (start == null) {
            return false;
        }
        return currentStart == null || start.isAfter(currentStart);
    }

    private static MetricDefDto assetAttrDef(String code, String name, String column) {
        return new MetricDefDto(code, name, "ASSET_ATTR", "证券与分类属性", "ASSET_ATTR",
                "TEXT", 2, "", 0, "", 0, "DIRECT_COLUMN", ASSET_TABLE, column, "TEXT", GRAIN_ASSET);
    }

    private static String textValue(List<MetricValueItem> items, String metricCode) {
        if (items == null || metricCode == null) {
            return null;
        }
        for (MetricValueItem item : items) {
            if (item != null && metricCode.equals(item.metricCode())) {
                return item.textValue();
            }
        }
        return null;
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second != null && !second.isBlank() ? second : null;
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
