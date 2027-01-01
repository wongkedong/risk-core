package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 无状态纯映射：按模板指标编码顺序将组合主数据与估值行映射为强类型指标项与多组合趋势序列。
 */
public final class OverviewMetricMapper {

    private OverviewMetricMapper() {
    }

    public static List<MetricValueItem> toRowItems(List<MetricDefDto> defs,
                                                   PortfolioItemDto portfolio, ValSummaryRow valRow) {
        List<MetricValueItem> items = new ArrayList<>(defs.size());
        for (MetricDefDto def : defs) {
            String code = def.metricCode();
            items.add(new MetricValueItem(code, numericValue(code, valRow), textValue(code, portfolio)));
        }
        return items;
    }

    /** 提取全局升序唯一日期轴。 */
    public static List<LocalDate> toUniqueSortedDates(List<ValSummaryRow> rows) {
        TreeSet<LocalDate> dates = new TreeSet<>();
        for (ValSummaryRow row : rows) {
            if (row != null && row.getValidDate() != null) {
                dates.add(row.getValidDate());
            }
        }
        return List.copyOf(dates);
    }

    /**
     * 按 portIds 顺序 × trendMetric 顺序生成序列，values 与 dates 等长对齐（缺失日期为 null）。
     */
    public static List<PortfolioMetricTrendSeries> toTrendSeries(List<String> portIds,
                                                                 Map<String, PortfolioItemDto> portfolioMap,
                                                                 List<MetricDefDto> trendDefs,
                                                                 List<LocalDate> dates,
                                                                 List<ValSummaryRow> rows) {
        List<PortfolioMetricTrendSeries> series = new ArrayList<>(portIds.size() * trendDefs.size());
        for (String portId : portIds) {
            PortfolioItemDto portfolio = portfolioMap == null ? null : portfolioMap.get(portId);
            String portName = portfolio == null ? null : portfolio.getPortName();
            Map<LocalDate, ValSummaryRow> rowByDate = new java.util.HashMap<>();
            for (ValSummaryRow row : rows) {
                if (row != null && portId.equals(row.getPortId()) && row.getValidDate() != null) {
                    rowByDate.put(row.getValidDate(), row);
                }
            }
            for (MetricDefDto def : trendDefs) {
                List<BigDecimal> values = new ArrayList<>(dates.size());
                for (LocalDate date : dates) {
                    values.add(numericValue(def.metricCode(), rowByDate.get(date)));
                }
                series.add(new PortfolioMetricTrendSeries(portId, portName, def.metricCode(), values));
            }
        }
        return series;
    }

    private static String textValue(String code, PortfolioItemDto portfolio) {
        if (portfolio == null) return null;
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

    private static BigDecimal numericValue(String code, ValSummaryRow row) {
        if (row == null) return null;
        return switch (code) {
            case "nav" -> row.getNav();
            case "lj_nav" -> row.getLjNav();
            case "net_asset" -> row.getNetAsset();
            case "total_asset" -> row.getTotalAsset();
            case "total_liability" -> row.getTotalLiability();
            case "shares" -> row.getShares();
            case "lever_ratio" -> row.getLeverRatio();
            default -> null;
        };
    }
}
