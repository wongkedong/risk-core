package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.NavPointDto;
import com.risk.analytics.overview.dto.OverviewSummaryDto;
import com.risk.analytics.overview.mapper.ck.OverviewCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 产品总览服务：组合权限前置 + 参数防守 + 单表查询编排。
 */
@Service
public class OverviewService {

    private static final long MAX_SERIES_SPAN_DAYS = 1096L;

    private final OverviewCkMapper overviewCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;

    public OverviewService(OverviewCkMapper overviewCkMapper,
                           PortfolioAccessPolicy portfolioAccessPolicy) {
        this.overviewCkMapper = overviewCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
    }

    public OverviewSummaryDto getSummary(String portId, LocalDate bizDate) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        if (bizDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizDate 不能为空");
        }
        return overviewCkMapper.findSummary(portId, bizDate);
    }

    public List<NavPointDto> getNavSeries(String portId, LocalDate startDate, LocalDate endDate) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 和 endDate 不能为空");
        }
        if (startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) > MAX_SERIES_SPAN_DAYS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间跨度不能超过 1096 天");
        }
        List<NavPointDto> points = overviewCkMapper.findNavSeries(portId, startDate, endDate);
        return points == null ? List.of() : points;
    }

    private void requirePortId(String portId) {
        if (portId == null || portId.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portId 不能为空");
        }
    }
}
