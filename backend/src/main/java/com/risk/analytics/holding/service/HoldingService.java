package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓分析服务：组合权限前置 + 参数防守 + 单表查询编排。
 */
@Service
public class HoldingService {

    private final HoldingCkMapper holdingCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;

    public HoldingService(HoldingCkMapper holdingCkMapper,
                          PortfolioAccessPolicy portfolioAccessPolicy) {
        this.holdingCkMapper = holdingCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
    }

    public List<String> getPenetrateTypes(String portId, LocalDate bizDate) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        if (bizDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizDate 不能为空");
        }
        List<String> types = holdingCkMapper.findPenetrateTypes(portId, bizDate);
        return types == null ? List.of() : types;
    }

    public List<HoldingItemDto> getHoldings(String portId, LocalDate bizDate, String penetrateType) {
        requirePortId(portId);
        portfolioAccessPolicy.assertReadable(portId);
        if (bizDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizDate 不能为空");
        }
        String filter = (penetrateType == null || penetrateType.isBlank()) ? null : penetrateType.trim();
        List<HoldingItemDto> items = holdingCkMapper.findHoldings(portId, bizDate, filter);
        return items == null ? List.of() : items;
    }

    private void requirePortId(String portId) {
        if (portId == null || portId.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "portId 不能为空");
        }
    }
}
