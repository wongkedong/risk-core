package com.risk.platform.auth.service;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import com.risk.common.QueryGuards;

/**
 * 组合数据权限守卫（ARCH-05 锚定接口）。
 */
public interface PortfolioAccessPolicy {

    int MAX_BATCH_PORTFOLIOS = QueryGuards.MAX_BATCH_PORTFOLIOS;

    void assertReadable(String portId);

    void assertCanAccessAll(List<String> portIds);

    Set<String> filterReadable(Collection<String> portIds);

    /** 授权或用户状态变更后立即失效指定用户的组合权限缓存。 */
    void evictUserCache(Long userId);
}
