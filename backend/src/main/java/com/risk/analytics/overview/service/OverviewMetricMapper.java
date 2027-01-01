package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 无状态纯映射：合并静态组合主数据与多宽表投影行，输出有序指标项与跨表趋势序列。
 */
public final class OverviewMetricMapper {

    private static final String STATIC_TABLE = "dwd_ptl_info";

    private OverviewMetricMapper() {
    }

    public static String resolveSourceTable(MetricDefDto def) {
        if (def == null) {
            return null;
        }
        if (def.sourceTable() != null && !def.sourceTable().isBlank()) {
            return def.sourceTable().trim();
        }
        if ("BASE_INFO".equals(def.sourceGroup())) {
            return STATIC_TABLE;
        }
        if ("VAL_SUMMARY".equals(def.sourceGroup())) {
            return "dwd_val_summary";
        }
        return null;
    }

    public static boolean isStaticDef(MetricDefDto def) {
        return STATIC_TABLE.equals(resolveSourceTable(def));
    }

    public static OverviewMetricRow toRow(String portId, LocalDate bizDate, List<MetricDefDto> defs,
                                          PortfolioItemDto portfolio,
                                          Map<ProjectedKey, Map<String, MetricValueItem>> projectedByKey) {
        Map<String, MetricValueItem> projected = bizDate == null
                ? Map.of()
                : projectedByKey.getOrDefault(new ProjectedKey(portId, bizDate), Map.of());
        List<MetricValueItem> items = new ArrayList<>(defs == null ? 0 : defs.size());
        if (defs != null) {
            for (MetricDefDto def : defs) {
                if (isStaticDef(def)) {
                    items.add(new MetricValueItem(def.metricCode(), null,
                            staticText(def.metricCode(), portfolio)));
                } else {
                    MetricValueItem item = projected.get(def.metricCode());
                    items.add(item != null ? item : new MetricValueItem(def.metricCode(), null, null));
                }
            }
        }
        String portName = portfolio == null ? null : portfolio.getPortName();
        return new OverviewMetricRow(portId, portName, bizDate, List.copyOf(items));
    }

    public static List<LocalDate> collectDates(List<ProjectedRow> rows) {
        TreeSet<LocalDate> dates = new TreeSet<>();
        if (rows != null) {
            for (ProjectedRow row : rows) {
                if (row != null && row.bizDate() != null) {
                    dates.add(row.bizDate());
                }
            }
        }
        return List.copyOf(dates);
    }

    public static Map<ProjectedKey, Map<String, BigDecimal>> indexTrendValues(List<ProjectedRow> rows) {
        Map<ProjectedKey, Map<String, BigDecimal>> index = new LinkedHashMap<>();
        if (rows == null) {
            return index;
        }
        for (ProjectedRow row : rows) {
            if (row == null || row.portId() == null || row.bizDate() == null) {
                continue;
            }
            ProjectedKey key = new ProjectedKey(row.portId(), row.bizDate());
            Map<String, BigDecimal> values = index.computeIfAbsent(key, k -> new HashMap<>());
            if (row.items() != null) {
                for (MetricValueItem item : row.items()) {
                    if (item != null && item.metricCode() != null) {
                        values.put(item.metricCode(), item.numericValue());
                    }
                }
            }
        }
        return index;
    }

    public static List<PortfolioMetricTrendSeries> toTrendSeries(
            List<String> portIds,
            Map<String, PortfolioItemDto> portfolioMap,
            List<MetricDefDto> trendDefs,
            List<LocalDate> dates,
            Map<ProjectedKey, Map<String, BigDecimal>> valueIndex) {
        List<PortfolioMetricTrendSeries> series = new ArrayList<>(portIds.size() * trendDefs.size());
        for (String portId : portIds) {
            PortfolioItemDto portfolio = portfolioMap == null ? null : portfolioMap.get(portId);
            String portName = portfolio == null ? null : portfolio.getPortName();
            for (MetricDefDto def : trendDefs) {
                List<BigDecimal> values = new ArrayList<>(dates.size());
                for (LocalDate date : dates) {
                    Map<String, BigDecimal> dayValues = valueIndex.get(new ProjectedKey(portId, date));
                    values.add(dayValues == null ? null : dayValues.get(def.metricCode()));
                }
                series.add(new PortfolioMetricTrendSeries(portId, portName, def.metricCode(), values));
            }
        }
        return series;
    }

    private static String staticText(String code, PortfolioItemDto portfolio) {
        if (portfolio == null) {
            return null;
        }
        return switch (code) {
            case "port_id" -> portfolio.getPortId();
            case "port_name" -> portfolio.getPortName();
            case "port_type" -> portfolio.getPortType();
            case "ccy" -> portfolio.getCcy();
            case "managers" -> portfolio.getManagers();
            case "deal_dept" -> portfolio.getDealDept();
            case "vdate" -> formatDate(portfolio.getVdate());
            case "mdate" -> formatDate(portfolio.getMdate());
            case "port_stat" -> portfolio.getPortStat();
            default -> null;
        };
    }

    private static String formatDate(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
