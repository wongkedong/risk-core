package com.risk.analytics.trade.service;

import com.risk.analytics.trade.dto.TradeItemDto;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 交易分析服务：组合权限前置 + 区间/分页防守 + 强制 LIMIT 分页查询编排。
 */
@Service
public class TradeService {

    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;

    private final TradeCkMapper tradeCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;

    public TradeService(TradeCkMapper tradeCkMapper,
                        PortfolioAccessPolicy portfolioAccessPolicy) {
        this.tradeCkMapper = tradeCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
    }

    public PageResult<TradeItemDto> getTrades(String portId, LocalDate startDate, LocalDate endDate,
                                              int page, int size) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        validateRange(startDate, endDate);
        if (page < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "size 必须在 1~200 之间");
        }
        long total = tradeCkMapper.countTrades(portId, startDate, endDate);
        long offset = (long) (page - 1) * size;
        List<TradeItemDto> items = tradeCkMapper.findTrades(portId, startDate, endDate, size, offset);
        return PageResult.of(items == null ? List.of() : items, page, size, total);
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

    private void requirePortId(String portId) {
        if (portId == null || portId.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portId 不能为空");
        }
    }
}
