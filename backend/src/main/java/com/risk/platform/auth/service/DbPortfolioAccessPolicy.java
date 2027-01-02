package com.risk.platform.auth.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.mapper.mysql.SysUserMapper;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 基于 data_scope（ALL/ASSIGNED，兼容历史 CUSTOM）与 sys_user_portfolio 的组合权限实现，
 * 授权组合列表带 60 秒本地缓存，支持按用户即时失效。
 */
@Service
public class DbPortfolioAccessPolicy implements PortfolioAccessPolicy {

    private static final String DATA_SCOPE_ALL = "ALL";

    private final SysUserMapper sysUserMapper;
    private final Cache<Long, Set<String>> portfolioCache = Caffeine.newBuilder()
            .expireAfterWrite(60, TimeUnit.SECONDS)
            .maximumSize(10_000)
            .build();

    public DbPortfolioAccessPolicy(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public void assertReadable(String portId) {
        UserPrincipal user = requireCurrentUser();
        if (DATA_SCOPE_ALL.equals(user.dataScope())) {
            return;
        }
        if (portId != null && readablePortIds(user).contains(portId)) {
            return;
        }
        throw new BizException(ErrorCode.FORBIDDEN, "无权访问该组合: " + portId);
    }

    @Override
    public void assertCanAccessAll(List<String> portIds) {
        if (portIds == null || portIds.isEmpty()
                || portIds.stream().anyMatch(portId -> portId == null || portId.isBlank())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
        }
        Set<String> distinctPortIds = portIds.stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinctPortIds.size() > MAX_BATCH_PORTFOLIOS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单次最多支持查询 20 个组合");
        }
        UserPrincipal user = requireCurrentUser();
        if (DATA_SCOPE_ALL.equals(user.dataScope())) {
            return;
        }
        Set<String> readable = readablePortIds(user);
        for (String portId : distinctPortIds) {
            if (!readable.contains(portId)) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合");
            }
        }
    }

    @Override
    public Set<String> filterReadable(Collection<String> portIds) {
        UserPrincipal user = requireCurrentUser();
        if (portIds == null || portIds.isEmpty()) {
            return Set.of();
        }
        if (DATA_SCOPE_ALL.equals(user.dataScope())) {
            return portIds.stream()
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        Set<String> readable = readablePortIds(user);
        return portIds.stream()
                .filter(Objects::nonNull)
                .filter(readable::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public void evictUserCache(Long userId) {
        if (userId == null) {
            portfolioCache.invalidateAll();
            return;
        }
        portfolioCache.invalidate(userId);
    }

    public void evictCache() {
        portfolioCache.invalidateAll();
    }

    private UserPrincipal requireCurrentUser() {
        UserPrincipal user = RequestContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return user;
    }

    private Set<String> readablePortIds(UserPrincipal user) {
        if (user.id() == null) {
            return Set.of();
        }
        return portfolioCache.get(user.id(), userId -> loadPortIds(userId));
    }

    private Set<String> loadPortIds(Long userId) {
        List<String> portIds = sysUserMapper.findPortIdsByUserId(userId);
        if (portIds == null || portIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(portIds);
    }
}
