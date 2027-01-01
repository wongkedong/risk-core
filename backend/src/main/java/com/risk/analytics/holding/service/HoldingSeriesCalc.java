package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingSeriesDailyRow;
import com.risk.analytics.holding.dto.HoldingSeriesDto;
import com.risk.analytics.holding.dto.HoldingSeriesItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 持仓时序纯计算类：按日拉链分类匹配、每日市值/占比计算与 Top 10 +「其他」归并。
 */
public final class HoldingSeriesCalc {

    public static final int MAX_CATEGORIES = 10;
    public static final String OTHER_CATEGORY = "其他";
    public static final String UNCLASSIFIED = "未分类";
    private static final int RATIO_SCALE = 6;
    private static final String GRAIN_ASSET = "ASSET";

    private HoldingSeriesCalc() {
    }

    /** 构建证券拉链投影指标定义（仅证券属性维度使用 dwd_ast_info）。 */
    public static MetricDefDto assetMetricDef(AllocationDimension dimension) {
        return new MetricDefDto(dimension.name(), dimension.displayName(), "ASSET_ATTR",
                "证券与分类属性", "ASSET_ATTR", "TEXT", 2, "", 0, "", 0,
                "DIRECT_COLUMN", dimension.sourceTable(), dimension.sourceColumn(), "TEXT", GRAIN_ASSET);
    }

    /** 提取按日聚合行中的去重 SEC_ID 集合（保持稳定顺序）。 */
    public static List<String> distinctSecIds(List<HoldingSeriesDailyRow> rows) {
        if (rows == null) {
            return List.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (HoldingSeriesDailyRow row : rows) {
            if (row != null && row.getSecId() != null && !row.getSecId().isBlank()) {
                ids.add(row.getSecId().trim());
            }
        }
        return List.copyOf(ids);
    }

    /**
     * 汇总每日分类市值与占比：按期末日（最后有数日期）市值降序保留 Top 10，其余归入「其他」；
     * 每日占比使用 HALF_UP scale 6，并通过残差回补保证非零总市值日各序列占比之和等于 1。
     */
    public static HoldingSeriesDto aggregate(List<HoldingSeriesDailyRow> rows,
                                             LocalDate startDate, LocalDate endDate,
                                             PenetrationMode mode, AllocationDimension dimension,
                                             List<AssetZipperRow> zipperRows) {
        String modeName = mode == null ? null : mode.name();
        String dimName = dimension == null ? null : dimension.name();
        Map<String, List<AssetZipperRow>> zipperIndex = indexZipper(zipperRows);
        TreeMap<LocalDate, Map<String, BigDecimal>> daily = new TreeMap<>();
        if (rows != null) {
            for (HoldingSeriesDailyRow row : rows) {
                if (row == null || row.getBizDate() == null) {
                    continue;
                }
                String category = categoryOf(row, dimension, zipperIndex);
                daily.computeIfAbsent(row.getBizDate(), key -> new LinkedHashMap<>())
                        .merge(category, safe(row.getFullMv()), BigDecimal::add);
            }
        }
        if (daily.isEmpty()) {
            return new HoldingSeriesDto(startDate, endDate, modeName, dimName,
                    List.of(), List.of(), List.of());
        }
        List<LocalDate> dates = List.copyOf(daily.keySet());
        Map<String, List<String>> buckets = buildBuckets(rankCategories(daily, dates));
        List<String> names = new ArrayList<>(buckets.keySet());
        int dayCount = dates.size();
        int seriesCount = names.size();
        Map<String, Integer> bucketOf = new HashMap<>();
        for (int s = 0; s < seriesCount; s++) {
            for (String source : buckets.get(names.get(s))) {
                bucketOf.put(source, s);
            }
        }
        List<List<BigDecimal>> mvMatrix = new ArrayList<>(seriesCount);
        for (int s = 0; s < seriesCount; s++) {
            mvMatrix.add(new ArrayList<>(Collections.nCopies(dayCount, BigDecimal.ZERO)));
        }
        List<BigDecimal> totals = new ArrayList<>(Collections.nCopies(dayCount, BigDecimal.ZERO));
        for (int d = 0; d < dayCount; d++) {
            for (Map.Entry<String, BigDecimal> entry : daily.get(dates.get(d)).entrySet()) {
                Integer index = bucketOf.get(entry.getKey());
                if (index == null) {
                    continue;
                }
                BigDecimal value = safe(entry.getValue());
                mvMatrix.get(index).set(d, mvMatrix.get(index).get(d).add(value));
                totals.set(d, totals.get(d).add(value));
            }
        }
        List<List<BigDecimal>> ratioMatrix = new ArrayList<>(seriesCount);
        for (int s = 0; s < seriesCount; s++) {
            ratioMatrix.add(new ArrayList<>(Collections.nCopies(dayCount, BigDecimal.ZERO)));
        }
        for (int d = 0; d < dayCount; d++) {
            BigDecimal total = totals.get(d);
            if (total.signum() == 0) {
                continue;
            }
            BigDecimal ratioSum = BigDecimal.ZERO;
            for (int s = 0; s < seriesCount; s++) {
                BigDecimal ratio = mvMatrix.get(s).get(d)
                        .divide(total, RATIO_SCALE, RoundingMode.HALF_UP);
                ratioMatrix.get(s).set(d, ratio);
                ratioSum = ratioSum.add(ratio);
            }
            BigDecimal residual = BigDecimal.ONE.subtract(ratioSum);
            if (residual.signum() != 0) {
                int last = seriesCount - 1;
                ratioMatrix.get(last).set(d, ratioMatrix.get(last).get(d).add(residual));
            }
        }
        List<HoldingSeriesItemDto> series = new ArrayList<>(seriesCount);
        for (int s = 0; s < seriesCount; s++) {
            series.add(new HoldingSeriesItemDto(names.get(s),
                    List.copyOf(mvMatrix.get(s)), List.copyOf(ratioMatrix.get(s))));
        }
        return new HoldingSeriesDto(startDate, endDate, modeName, dimName,
                dates, List.copyOf(totals), List.copyOf(series));
    }

    private static Map<String, List<String>> buildBuckets(List<String> ranked) {
        Map<String, List<String>> buckets = new LinkedHashMap<>();
        int kept = Math.min(MAX_CATEGORIES, ranked.size());
        for (int i = 0; i < kept; i++) {
            buckets.computeIfAbsent(ranked.get(i), key -> new ArrayList<>()).add(ranked.get(i));
        }
        if (ranked.size() > MAX_CATEGORIES) {
            List<String> other = buckets.computeIfAbsent(OTHER_CATEGORY, key -> new ArrayList<>());
            for (int i = MAX_CATEGORIES; i < ranked.size(); i++) {
                other.add(ranked.get(i));
            }
        }
        return buckets;
    }

    private static List<String> rankCategories(TreeMap<LocalDate, Map<String, BigDecimal>> daily,
                                               List<LocalDate> dates) {
        Set<String> all = new LinkedHashSet<>();
        Map<String, BigDecimal> cumulative = new HashMap<>();
        for (Map<String, BigDecimal> dayMap : daily.values()) {
            for (Map.Entry<String, BigDecimal> entry : dayMap.entrySet()) {
                all.add(entry.getKey());
                cumulative.merge(entry.getKey(), safe(entry.getValue()), BigDecimal::add);
            }
        }
        Map<String, BigDecimal> lastDay = daily.get(dates.get(dates.size() - 1));
        BigDecimal lastTotal = BigDecimal.ZERO;
        for (BigDecimal value : lastDay.values()) {
            lastTotal = lastTotal.add(safe(value));
        }
        boolean useCumulative = lastTotal.signum() == 0;
        List<String> ranked = new ArrayList<>(all);
        Comparator<String> byRankMv = Comparator.comparing(
                (String category) -> useCumulative ? cumulative.getOrDefault(category, BigDecimal.ZERO)
                        : lastDay.getOrDefault(category, BigDecimal.ZERO),
                Comparator.reverseOrder());
        Comparator<String> byCumulative = Comparator.comparing(
                (String category) -> cumulative.getOrDefault(category, BigDecimal.ZERO),
                Comparator.reverseOrder());
        ranked.sort(byRankMv.thenComparing(byCumulative).thenComparing(Comparator.naturalOrder()));
        return ranked;
    }

    private static Map<String, List<AssetZipperRow>> indexZipper(List<AssetZipperRow> zipperRows) {
        Map<String, List<AssetZipperRow>> index = new HashMap<>();
        if (zipperRows == null) {
            return index;
        }
        for (AssetZipperRow row : zipperRows) {
            if (row != null && row.secId() != null && !row.secId().isBlank()) {
                index.computeIfAbsent(row.secId().trim(), key -> new ArrayList<>()).add(row);
            }
        }
        return index;
    }

    private static String categoryOf(HoldingSeriesDailyRow row, AllocationDimension dimension,
                                     Map<String, List<AssetZipperRow>> zipperIndex) {
        String raw = null;
        if (dimension == AllocationDimension.ACCOUNT_CLASS_TYPE) {
            raw = row.getAccountClassType();
        } else if (dimension == AllocationDimension.CURRENCY) {
            raw = row.getCurrency();
        } else if (dimension != null && row.getSecId() != null) {
            raw = assetValue(zipperIndex.get(row.getSecId().trim()), row.getBizDate(), dimension.name());
        }
        return raw == null || raw.isBlank() ? UNCLASSIFIED : raw.trim();
    }

    private static String assetValue(List<AssetZipperRow> candidates, LocalDate bizDate, String metricCode) {
        if (candidates == null || bizDate == null) {
            return null;
        }
        for (AssetZipperRow row : candidates) {
            if (row.startDate() == null || row.endDate() == null
                    || bizDate.isBefore(row.startDate()) || bizDate.isAfter(row.endDate())) {
                continue;
            }
            String value = textValue(row.items(), metricCode);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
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

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
