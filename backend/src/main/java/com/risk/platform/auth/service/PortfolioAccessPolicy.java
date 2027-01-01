package com.risk.platform.auth.service;

import java.util.Collection;
import java.util.Set;

/**
 * 组合数据权限守卫（ARCH-05 锚定接口）。
 */
public interface PortfolioAccessPolicy {

    void assertReadable(String portId);

    Set<String> filterReadable(Collection<String> portIds);
}
