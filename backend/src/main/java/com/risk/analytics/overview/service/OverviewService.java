package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.common.PageResult;
import com.risk.common.QueryGuards;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.service.MetricTemplateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览服务：组合权限 + 区间/分页防守 + 模板解析，查询执行委派 OverviewSourceCoordinator。
 */
@Service
public class OverviewService {

    private static final String MODULE_KEY = "overview";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;

    private final OverviewSourceCoordinator sourceCoordinator;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final MetricTemplateService metricTemplateService;

    @Autowired
    public OverviewService(OverviewSourceCoordinator sourceCoordinator,
                           PortfolioAccessPolicy portfolioAccessPolicy,
                           MetricTemplateService metricTemplateService) {
        this.sourceCoordinator = sourceCoordinator;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metricTemplateService = metricTemplateService;
    }

    public PageResult<OverviewMetricRow> getRecords(List<String> portIds, LocalDate startDate,
                                                    LocalDate endDate, Long templateId,
                                                    int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        QueryGuards.requirePaging(page, size, MAX_PAGE_SIZE);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        return sourceCoordinator.getRecords(normalizedPortIds, startDate, endDate, tpl, page, size);
    }

    public OverviewTrendDto getTrends(List<String> portIds, LocalDate startDate,
                                      LocalDate endDate, Long templateId) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        return sourceCoordinator.getTrends(normalizedPortIds, startDate, endDate, tpl);
    }
}
