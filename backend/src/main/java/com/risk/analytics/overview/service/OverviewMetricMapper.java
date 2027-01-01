package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricTrendSeries;
import com.risk.platform.metric.dto.MetricValueItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 无状态纯映射：按模板指标编码顺序将组合主数据与估值行映射为强类型指标项与趋势序列。
 */
public final class OverviewMetricMapper {

    private OverviewMetricMapper() {
    }

    public static List<MetricValueItem> toSnapshotItems(List<MetricDefDto> defs,
                                                        PortfolioItemDto portfolio, ValSummaryRow valRow) {
        List<MetricValueItem> items = new ArrayList<>(defs.size());
        for (MetricDefDto def : defs) {
            String code = def.metricCode();
            items.add(new MetricValueItem(code, numericValue(code, valRow), textValue(code, portfolio)));
        }
        return items;
    }

    public static List<LocalDate> toDates(List<ValSummaryRow> rows) {
        List<LocalDate> dates = new ArrayList<>(rows.size());
        for (ValSummaryRow row : rows) {
            dates.add(row.getValidDate());
        }
        return dates;
    }

    public static List<MetricTrendSeries> toTrendSeries(List<MetricDefDto> trendDefs, List<ValSummaryRow> rows) {
        List<MetricTrendSeries> series = new ArrayList<>(trendDefs.size());
        for (MetricDefDto def : trendDefs) {
            List<BigDecimal> values = new ArrayList<>(rows.size());
            for (ValSummaryRow row : rows) {
                values.add(numericValue(def.metricCode(), row));
            }
            series.add(new MetricTrendSeries(def.metricCode(), values));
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
