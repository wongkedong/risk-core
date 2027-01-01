package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.service.MetricTemplateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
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

    public OverviewService(PortfolioAccessPolicy portfolioAccessPolicy,
                           MetricTemplateService metricTemplateService,
                           OverviewSourceCoordinator sourceCoordinator) {
        this(sourceCoordinator, portfolioAccessPolicy, metricTemplateService);
    }

    public OverviewService(CkMetricProjector metricProjector,
                           PortfolioAccessPolicy portfolioAccessPolicy,
                           MetricTemplateService metricTemplateService,
                           MetaService metaService) {
        this(new OverviewSourceCoordinator(metricProjector, metaService),
                portfolioAccessPolicy, metricTemplateService);
    }

    public PageResult<OverviewMetricRow> getRecords(List<String> portIds, LocalDate startDate,
                                                    LocalDate endDate, Long templateId,
                                                    int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        validatePaging(page, size);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        return sourceCoordinator.getRecords(normalizedPortIds, startDate, endDate, tpl, page, size);
    }

    public OverviewTrendDto getTrends(List<String> portIds, LocalDate startDate,
                                      LocalDate endDate, Long templateId) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalizedPortIds = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        return sourceCoordinator.getTrends(normalizedPortIds, startDate, endDate, tpl);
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
