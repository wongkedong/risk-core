package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.AllocationSliceDto;
import com.risk.analytics.holding.dto.HoldingAllocationDto;
import com.risk.analytics.holding.dto.HoldingDetailRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.HoldingNetAssetDto;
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
 * 持仓资产配置纯计算类：拉链有效期匹配、分类聚合与占比精确 BigDecimal 计算。
 */
public final class HoldingAllocationCalc {

    public static final String UNCLASSIFIED = "未分类";
    private static final int RATIO_SCALE = 6;

    private HoldingAllocationCalc() {
    }

    /** 全量持仓全价市值合计（分母口径）。 */
    public static BigDecimal totalFullMv(List<HoldingItemDto> rows) {
        BigDecimal total = BigDecimal.ZERO;
        if (rows == null) {
            return total;
        }
        for (HoldingItemDto row : rows) {
            total = total.add(safe(row == null ? null : row.getFullMv()));
        }
        return total;
    }

    /** 按单日 bizDate 建立证券拉链分类索引（仅保留非空分类值）。 */
    public static Map<String, String> assetCategoryIndex(List<AssetZipperRow> zipperRows,
                                                         LocalDate bizDate, String metricCode) {
        Map<String, String> index = new HashMap<>();
        if (zipperRows == null || bizDate == null) {
            return index;
        }
        for (AssetZipperRow row : zipperRows) {
            if (row == null || row.secId() == null || row.secId().isBlank()
                    || !covers(row.startDate(), row.endDate(), bizDate)) {
                continue;
            }
            String value = textValue(row.items(), metricCode);
            if (value != null && !value.isBlank()) {
                index.put(row.secId().trim(), value.trim());
            }
        }
        return index;
    }

    /** 解析单行持仓在指定维度下的分类名称，缺失或空白统一归入「未分类」。 */
    public static String categoryOf(HoldingItemDto row, AllocationDimension dimension,
                                    Map<String, String> assetCategories) {
        if (row == null || dimension == null) {
            return UNCLASSIFIED;
        }
        String raw;
        if (dimension == AllocationDimension.ACCOUNT_CLASS_TYPE) {
            raw = row.getAccountClassType();
        } else if (dimension == AllocationDimension.CURRENCY) {
            raw = row.getCcy();
        } else {
            raw = assetCategories == null || row.getSecId() == null
                    ? null : assetCategories.get(row.getSecId().trim());
        }
        return raw == null || raw.isBlank() ? UNCLASSIFIED : raw.trim();
    }

    /** 按分类汇总 fullMv 与占比，结果按 fullMv 降序、分类名升序稳定排序。 */
    public static HoldingAllocationDto aggregate(List<HoldingItemDto> rows, LocalDate bizDate,
                                                 PenetrationMode mode, AllocationDimension dimension,
                                                 Map<String, String> assetCategories) {
        List<HoldingItemDto> safeRows = rows == null ? List.of() : rows;
        BigDecimal total = totalFullMv(safeRows);
        Map<String, Accumulator> grouped = new LinkedHashMap<>();
        for (HoldingItemDto row : safeRows) {
            if (row == null) {
                continue;
            }
            String category = categoryOf(row, dimension, assetCategories);
            Accumulator acc = grouped.computeIfAbsent(category, key -> new Accumulator());
            acc.fullMv = acc.fullMv.add(safe(row.getFullMv()));
            String secId = row.getSecId() == null ? "" : row.getSecId().trim();
            acc.secIds.add(secId);
        }
        List<AllocationSliceDto> slices = new ArrayList<>(grouped.size());
        for (Map.Entry<String, Accumulator> entry : grouped.entrySet()) {
            Accumulator acc = entry.getValue();
            slices.add(new AllocationSliceDto(entry.getKey(), acc.fullMv,
                    ratio(acc.fullMv, total), acc.secIds.size()));
        }
        slices.sort(Comparator.comparing(AllocationSliceDto::fullMv, Comparator.reverseOrder())
                .thenComparing(AllocationSliceDto::category));
        return new HoldingAllocationDto(bizDate, mode == null ? null : mode.name(),
                dimension == null ? null : dimension.name(), total, List.copyOf(slices));
    }

    /** 组装持仓详情行：同时计算 mvRatio 与 navRatio（净资产缺失/非正时返回 null）。 */
    public static HoldingDetailRowDto toDetailRow(HoldingItemDto row, String portName,
                                                  String category, BigDecimal totalFullMv,
                                                  BigDecimal netAsset) {
        BigDecimal fullMv = row.getFullMv();
        return new HoldingDetailRowDto(row.getPortId(), portName, row.getSecId(), row.getSecName(),
                category, row.getAccountClassType(), row.getPenetrateType(), row.getHoldingAmount(),
                fullMv, row.getFullCost(), row.getGainloss(),
                ratio(fullMv, totalFullMv), ratio(fullMv, netAsset));
    }

    /** 在拉链候选行中按 SEC_ID 与业务日精确匹配第一条有效期覆盖记录。 */
    public static AssetZipperRow matchZipperRow(List<AssetZipperRow> rows, String secId, LocalDate bizDate) {
        if (rows == null || secId == null || secId.isBlank() || bizDate == null) {
            return null;
        }
        String normalized = secId.trim();
        for (AssetZipperRow row : rows) {
            if (row == null || row.secId() == null || !normalized.equals(row.secId().trim())) {
                continue;
            }
            if (covers(row.startDate(), row.endDate(), bizDate)) {
                return row;
            }
        }
        return null;
    }

    /** 将投影条目按指标编码写入值索引。 */
    public static void putItems(Map<String, MetricValueItem> target, List<MetricValueItem> items) {
        if (items == null) {
            return;
        }
        for (MetricValueItem item : items) {
            if (item != null && item.metricCode() != null) {
                target.put(item.metricCode(), item);
            }
        }
    }

    /** 按模板原始指标顺序组装输出条目，缺失指标补空值占位。 */
    public static List<MetricValueItem> orderItems(List<MetricDefDto> defs,
                                                   Map<String, MetricValueItem> valueMap) {
        List<MetricValueItem> ordered = new ArrayList<>(defs.size());
        for (MetricDefDto def : defs) {
            if (def == null) {
                continue;
            }
            MetricValueItem item = valueMap.get(def.metricCode());
            ordered.add(item != null ? item : new MetricValueItem(def.metricCode(), null, null));
        }
        return List.copyOf(ordered);
    }

    /** 将批量净资产查询结果索引化为 portId -> NET_ASSET。 */
    public static Map<String, BigDecimal> indexNetAssets(List<HoldingNetAssetDto> rows) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        if (rows == null) {
            return map;
        }
        for (HoldingNetAssetDto row : rows) {
            if (row != null && row.getPortId() != null && !row.getPortId().isBlank()) {
                map.put(row.getPortId().trim(), row.getNetAsset());
            }
        }
        return map;
    }

    private static BigDecimal ratio(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() <= 0) {
            return null;
        }
        return safe(numerator).divide(denominator, RATIO_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean covers(LocalDate startDate, LocalDate endDate, LocalDate bizDate) {
        return startDate != null && endDate != null && bizDate != null
                && !bizDate.isBefore(startDate) && !bizDate.isAfter(endDate);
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

    private static final class Accumulator {
        private BigDecimal fullMv = BigDecimal.ZERO;
        private final Set<String> secIds = new LinkedHashSet<>();
    }
}
