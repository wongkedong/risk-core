package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewSnapshotDto;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.ValSummaryRow;
import com.risk.analytics.overview.mapper.ck.OverviewCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.service.MetricTemplateService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 产品总览服务：组合权限前置 + 模板解析 + 按 source_group 按需查表与多序列映射。
 */
@Service
public class OverviewService {

    private static final String MODULE_KEY = "overview";
    private static final String SOURCE_BASE_INFO = "BASE_INFO";
    private static final String SOURCE_VAL_SUMMARY = "VAL_SUMMARY";
    private static final long MAX_SERIES_SPAN_DAYS = 1096L;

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

    public OverviewSnapshotDto getSummary(String portId, LocalDate bizDate, Long templateId) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        if (bizDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizDate 不能为空");
        }
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        PortfolioItemDto portfolio = tpl.sourceGroups().contains(SOURCE_BASE_INFO)
                ? findPortfolio(portId) : null;
        ValSummaryRow valRow = tpl.sourceGroups().contains(SOURCE_VAL_SUMMARY)
                ? overviewCkMapper.selectSummary(portId, bizDate) : null;
        return new OverviewSnapshotDto(portId, bizDate, tpl.templateId(),
                OverviewMetricMapper.toSnapshotItems(tpl.metricDefs(), portfolio, valRow));
    }

    public OverviewTrendDto getTrends(String portId, LocalDate startDate, LocalDate endDate, Long templateId) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        validateRange(startDate, endDate);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        if (tpl.trendMetricDefs().isEmpty()) {
            return new OverviewTrendDto(portId, startDate, endDate, tpl.templateId(), List.of(), List.of());
        }
        List<ValSummaryRow> rows = overviewCkMapper.selectValSeries(portId, startDate, endDate);
        if (rows == null) rows = List.of();
        return new OverviewTrendDto(portId, startDate, endDate, tpl.templateId(),
                OverviewMetricMapper.toDates(rows),
                OverviewMetricMapper.toTrendSeries(tpl.trendMetricDefs(), rows));
    }

    private PortfolioItemDto findPortfolio(String portId) {
        List<PortfolioItemDto> portfolios = metaService.listPortfolios(portId);
        if (portfolios == null) return null;
        return portfolios.stream()
                .filter(p -> p != null && portId.equals(p.getPortId()))
                .findFirst().orElse(null);
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 和 endDate 不能为空");
        }
        if (startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) > MAX_SERIES_SPAN_DAYS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间跨度不能超过 1096 天");
        }
    }

    private void requirePortId(String portId) {
        if (portId == null || portId.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portId 不能为空");
        }
    }
}
