package com.risk.analytics.trade.service;

import com.risk.analytics.trade.dto.TradeAggRowDto;
import com.risk.analytics.trade.dto.TradeDailyAggDto;
import com.risk.analytics.trade.dto.TradeDailyPointDto;
import com.risk.analytics.trade.dto.TradeDistSliceDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 交易统计纯计算类：KPI 走势归并、内存分类归并、占比计算（和恒等于 1）与 Top-10「其他」归并。
 */
public final class TradeSummaryCalc {

    public static final String UNCLASSIFIED = "未分类";
    public static final String OTHERS = "其他";
    public static final String NAME_METRIC = "sec_name";
    public static final String ABBR_METRIC = "sec_abbr";
    public static final int TOP_N = 10;
    private static final int SCALE = 6;
    private static final BigDecimal ONE = BigDecimal.ONE.setScale(SCALE, RoundingMode.HALF_UP);

    private TradeSummaryCalc() {
    }

    /** 按日走势归并：TRAN_DATE 升序，空值行剔除，金额空值按 0 处理。 */
    public static List<TradeDailyPointDto> dailySeries(List<TradeDailyAggDto> rows) {
        Map<LocalDate, long[]> counts = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> amounts = new LinkedHashMap<>();
        if (rows != null) {
            for (TradeDailyAggDto row : rows) {
                if (row == null || row.getTranDate() == null) {
                    continue;
                }
                LocalDate date = row.getTranDate();
                counts.putIfAbsent(date, new long[1]);
                counts.get(date)[0] += row.getTradeCount();
                amounts.merge(date, safe(row.getTotalAmount()), BigDecimal::add);
            }
        }
        List<TradeDailyPointDto> points = new ArrayList<>(counts.size());
        for (Map.Entry<LocalDate, long[]> entry : counts.entrySet()) {
            points.add(new TradeDailyPointDto(entry.getKey(), entry.getValue()[0],
                    amounts.getOrDefault(entry.getKey(), BigDecimal.ZERO)));
        }
        points.sort(Comparator.comparing(TradeDailyPointDto::tranDate));
        return List.copyOf(points);
    }

    /**
     * 分布归并：原始分组值（可选经 categoryOverrides 映射，如 SEC_ID -> 分类）空值归「未分类」，
     * 按 totalAmount 降序保留前 10，其余并入「其他」；占比之和恒等于 1。
     */
    public static List<TradeDistSliceDto> distribute(List<TradeAggRowDto> rows,
                                                     Map<String, String> categoryOverrides) {
        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        Map<String, BigDecimal> fees = new LinkedHashMap<>();
        if (rows != null) {
            for (TradeAggRowDto row : rows) {
                if (row == null) {
                    continue;
                }
                String category = categoryOf(row, categoryOverrides);
                counts.computeIfAbsent(category, key -> new long[1])[0] += row.getTradeCount();
                amounts.merge(category, safe(row.getTotalAmount()), BigDecimal::add);
                fees.merge(category, safe(row.getTotalFee()), BigDecimal::add);
            }
        }
        if (counts.isEmpty()) {
            return List.of();
        }
        BigDecimal totalAmount = amounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<String> ordered = counts.keySet().stream()
                .sorted(Comparator
                        .comparing((String key) -> amounts.getOrDefault(key, BigDecimal.ZERO)).reversed()
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
        List<TradeDistSliceDto> slices = new ArrayList<>();
        List<String> topKeys = ordered.size() > TOP_N ? ordered.subList(0, TOP_N) : ordered;
        for (String key : topKeys) {
            slices.add(new TradeDistSliceDto(key, counts.get(key)[0],
                    amounts.getOrDefault(key, BigDecimal.ZERO), fees.getOrDefault(key, BigDecimal.ZERO),
                    BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP)));
        }
        boolean hasOthers = ordered.size() > TOP_N;
        if (hasOthers) {
            List<String> otherKeys = ordered.subList(TOP_N, ordered.size());
            long otherCount = 0L;
            BigDecimal otherAmount = BigDecimal.ZERO;
            BigDecimal otherFee = BigDecimal.ZERO;
            for (String key : otherKeys) {
                otherCount += counts.get(key)[0];
                otherAmount = otherAmount.add(amounts.getOrDefault(key, BigDecimal.ZERO));
                otherFee = otherFee.add(fees.getOrDefault(key, BigDecimal.ZERO));
            }
            slices.add(new TradeDistSliceDto(OTHERS, otherCount, otherAmount, otherFee,
                    BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP)));
        }
        fillRatios(slices, totalAmount);
        return List.copyOf(slices);
    }

    /** SEC_ID -> 分类名称索引：拉链取最新有效期行，缺失或空值归「未分类」。 */
    public static Map<String, String> secCategoryIndex(List<AssetZipperRow> zipperRows, String metricCode) {
        Map<String, String> categories = new HashMap<>();
        for (Map.Entry<String, AssetZipperRow> entry : latestAssetRows(zipperRows).entrySet()) {
            String value = textValue(entry.getValue().items(), metricCode);
            categories.put(entry.getKey(), value == null || value.isBlank() ? UNCLASSIFIED : value.trim());
        }
        return categories;
    }

    /** secId -> 最新拉链行（START_DATE 最晚优先）。 */
    public static Map<String, AssetZipperRow> latestAssetRows(List<AssetZipperRow> zipperRows) {
        Map<String, AssetZipperRow> latest = new HashMap<>();
        if (zipperRows == null) {
            return latest;
        }
        for (AssetZipperRow row : zipperRows) {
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

    /** 按 metricCode 提取文本值。 */
    public static String textValue(List<MetricValueItem> items, String metricCode) {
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

    /** 首个非空白文本：证券名称回退简称使用。 */
    public static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second != null && !second.isBlank() ? second : null;
    }

    private static void fillRatios(List<TradeDistSliceDto> slices, BigDecimal totalAmount) {
        if (totalAmount.signum() == 0) {
            return;
        }
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < slices.size(); i++) {
            TradeDistSliceDto slice = slices.get(i);
            boolean isOthers = OTHERS.equals(slice.category()) && i == slices.size() - 1;
            BigDecimal ratio;
            if (isOthers) {
                ratio = ONE.subtract(allocated).setScale(SCALE, RoundingMode.HALF_UP);
            } else {
                ratio = slice.totalAmount().divide(totalAmount, SCALE, RoundingMode.HALF_UP);
                allocated = allocated.add(ratio);
            }
            slices.set(i, new TradeDistSliceDto(slice.category(), slice.tradeCount(), slice.totalAmount(),
                    slice.totalFee(), ratio));
        }
        boolean hasOthers = !slices.isEmpty() && OTHERS.equals(slices.get(slices.size() - 1).category());
        if (!hasOthers) {
            BigDecimal sum = slices.stream().map(TradeDistSliceDto::amountRatio)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            TradeDistSliceDto first = slices.get(0);
            slices.set(0, new TradeDistSliceDto(first.category(), first.tradeCount(), first.totalAmount(),
                    first.totalFee(), first.amountRatio().add(ONE.subtract(sum))));
        }
    }

    private static String categoryOf(TradeAggRowDto row, Map<String, String> overrides) {
        String raw = row.getCategory() == null || row.getCategory().isBlank()
                ? null : row.getCategory().trim();
        if (raw == null) {
            return UNCLASSIFIED;
        }
        String override = overrides == null ? null : overrides.get(raw);
        return override == null || override.isBlank() ? raw : override;
    }

    private static boolean isLater(AssetZipperRow candidate, AssetZipperRow current) {
        LocalDate start = candidate.startDate();
        if (start == null) {
            return false;
        }
        return current.startDate() == null || start.isAfter(current.startDate());
    }

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
