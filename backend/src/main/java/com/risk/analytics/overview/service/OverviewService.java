package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.analytics.overview.mapper.ck.OverviewCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.service.MetricTemplateService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 产品总览服务：批量组合权限 + 区间/分页防守 + 按需查表与多组合趋势对齐。
 */
@Service
public class OverviewService {

    private static final String MODULE_KEY = "overview";
    private static final String SOURCE_VAL_SUMMARY = "VAL_SUMMARY";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;

    private final OverviewCkMapper overviewCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;

    public OverviewService(OverviewCkMapper overviewCkMapper,
                           PortfolioAccessPolicy portfolioAccessPolicy,
                           MetricTemplateService metricTemplateService,
                           MetaService metaService) {
        this.overviewCkMapper = overviewCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metricTemplateService = metricTemplateService;
        this.metaService = metaService;
    }

    public PageResult<OverviewMetricRow> getRecords(List<String> portIds, LocalDate startDate,
                                                    LocalDate endDate, Long templateId,
                                                    int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        validatePaging(page, size);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        if (!tpl.sourceGroups().contains(SOURCE_VAL_SUMMARY)) {
            return staticBaseInfoPage(normalizedPortIds, tpl, page, size);
        }
        long total = overviewCkMapper.countValRecords(normalizedPortIds, startDate, endDate);
        long offset = (long) (page - 1) * size;
        List<ValSummaryRow> valRows = overviewCkMapper.selectValRecordsPage(
                normalizedPortIds, startDate, endDate, size, offset);
        if (valRows == null || valRows.isEmpty()) {
            return PageResult.of(List.of(), page, size, total);
        }
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap(normalizedPortIds);
        List<OverviewMetricRow> rows = new ArrayList<>(valRows.size());
        for (ValSummaryRow valRow : valRows) {
            PortfolioItemDto portfolio = portfolioMap.get(valRow.getPortId());
            String portName = portfolio == null ? null : portfolio.getPortName();
            rows.add(new OverviewMetricRow(valRow.getPortId(), portName, valRow.getValidDate(),
                    OverviewMetricMapper.toRowItems(tpl.metricDefs(), portfolio, valRow)));
        }
        return PageResult.of(rows, page, size, total);
    }

    public OverviewTrendDto getTrends(List<String> portIds, LocalDate startDate,
                                      LocalDate endDate, Long templateId) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        if (tpl.trendMetricDefs().isEmpty()) {
            return new OverviewTrendDto(normalizedPortIds, startDate, endDate,
                    tpl.templateId(), List.of(), List.of());
        }
        List<ValSummaryRow> rows = overviewCkMapper.selectValSeriesBatch(
                normalizedPortIds, startDate, endDate);
        if (rows == null) {
            rows = List.of();
        }
        List<LocalDate> dates = OverviewMetricMapper.toUniqueSortedDates(rows);
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap(normalizedPortIds);
        List<PortfolioMetricTrendSeries> series = OverviewMetricMapper.toTrendSeries(
                normalizedPortIds, portfolioMap, tpl.trendMetricDefs(), dates, rows);
        return new OverviewTrendDto(normalizedPortIds, startDate, endDate,
                tpl.templateId(), dates, series);
    }

    private PageResult<OverviewMetricRow> staticBaseInfoPage(List<String> portIds,
                                                             ResolvedTemplate tpl,
                                                             int page, int size) {
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap(portIds);
        List<OverviewMetricRow> rows = new ArrayList<>(portIds.size());
        for (String portId : portIds) {
            PortfolioItemDto portfolio = portfolioMap.get(portId);
            String portName = portfolio == null ? null : portfolio.getPortName();
            rows.add(new OverviewMetricRow(portId, portName, null,
                    OverviewMetricMapper.toRowItems(tpl.metricDefs(), portfolio, null)));
        }
        long offset = (long) (page - 1) * size;
        int from = (int) Math.min(offset, rows.size());
        int to = (int) Math.min(offset + size, rows.size());
        return PageResult.of(rows.subList(from, to), page, size, rows.size());
    }

    private Map<String, PortfolioItemDto> loadPortfolioMap(List<String> portIds) {
        Map<String, PortfolioItemDto> map = new LinkedHashMap<>();
        List<PortfolioItemDto> all = metaService.listPortfolios(null);
        if (all != null) {
            for (PortfolioItemDto item : all) {
                if (item != null && item.getPortId() != null) {
                    map.put(item.getPortId(), item);
                }
            }
        }
        for (String portId : portIds) {
            if (map.containsKey(portId)) {
                continue;
            }
            List<PortfolioItemDto> matched = metaService.listPortfolios(portId);
            if (matched == null) {
                continue;
            }
            for (PortfolioItemDto item : matched) {
                if (item != null && portId.equals(item.getPortId())) {
                    map.put(portId, item);
                    break;
                }
            }
        }
        return map;
    }

    private List<String> normalizePortIds(List<String> portIds) {
        if (portIds == null || portIds.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        for (String portId : portIds) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
            }
            distinct.add(portId);
        }
        if (distinct.size() > PortfolioAccessPolicy.MAX_BATCH_PORTFOLIOS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单次最多支持查询 20 个组合");
        }
        return List.copyOf(distinct);
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 和 endDate 不能为空");
        }
        if (startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) > MAX_RANGE_DAYS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间跨度不能超过 366 天");
        }
    }

    private void validatePaging(int page, int size) {
        if (page < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "size 必须在 1~200 之间");
        }
    }
}
