package com.risk.platform.auth.service;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 组合数据权限守卫（ARCH-05 锚定接口）。
 */
public interface PortfolioAccessPolicy {

    int MAX_BATCH_PORTFOLIOS = 20;

    void assertReadable(String portId);

    void assertCanAccessAll(List<String> portIds);

    Set<String> filterReadable(Collection<String> portIds);
}
