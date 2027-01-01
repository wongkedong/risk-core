package com.risk.arch.fixtures.analytics.overview.service;

import com.risk.arch.fixtures.platform.auth.service.PortfolioAccessPolicy;

/** 合规样本：Service 通过 PortfolioAccessPolicy 完成组合权限闭环。 */
public class GoodOverviewService {
    private final PortfolioAccessPolicy policy;

    public GoodOverviewService(PortfolioAccessPolicy policy) {
        this.policy = policy;
    }

    public String handle() {
        return policy == null ? "no-policy" : "ok";
    }
}
