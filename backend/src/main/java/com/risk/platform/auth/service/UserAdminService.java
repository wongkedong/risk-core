package com.risk.platform.auth.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.dto.AdminUserDto;
import com.risk.platform.auth.dto.ResetPasswordRequest;
import com.risk.platform.auth.dto.SaveUserRequest;
import com.risk.platform.auth.dto.UserPortfolioAuthRequest;
import com.risk.platform.auth.entity.SysUser;
import com.risk.platform.auth.mapper.mysql.UserAdminMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 管理端用户服务：用户 CRUD、重置密码、防自锁/末位管理员护栏与组合授权事务保存。
 */
@Service
public class UserAdminService {

    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_USER = "USER";
    private static final String SCOPE_ALL = "ALL";
    private static final String SCOPE_ASSIGNED = "ASSIGNED";
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_PORTFOLIOS = 500;
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_LENGTH = 64;

    private final UserAdminMapper userAdminMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserAdminService(UserAdminMapper userAdminMapper,
                            PortfolioAccessPolicy portfolioAccessPolicy) {
        this.userAdminMapper = userAdminMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
    }

    public PageResult<AdminUserDto> pageUsers(String keyword, String roleCode, Integer enabled,
                                              int page, int size) {
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String normalizedRole = roleCode == null || roleCode.isBlank() ? null : requireRole(roleCode);
        Integer normalizedEnabled = enabled == null ? null : requireEnabledFlag(enabled);
        int safePage = Math.max(page, 1);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        long total = userAdminMapper.countUsers(normalizedKeyword, normalizedRole, normalizedEnabled);
        if (total == 0) {
            return PageResult.empty(safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<SysUser> rows = userAdminMapper.selectUsers(normalizedKeyword, normalizedRole,
                normalizedEnabled, offset, safeSize);
        List<AdminUserDto> items = rows == null ? List.of() : rows.stream().map(this::toDto).toList();
        return PageResult.of(items, safePage, safeSize, total);
    }

    public AdminUserDto createUser(SaveUserRequest request) {
        requireRequest(request);
        String username = requireText(request.getUsername(), "用户名不能为空");
        String password = requirePassword(request.getPassword());
        String role = request.getRoleCode() == null || request.getRoleCode().isBlank()
                ? ROLE_USER : requireRole(request.getRoleCode());
        String requestedScope = normalizeScope(request.getDataScope());
        String scope = requestedScope == null
                ? (ROLE_ADMIN.equals(role) ? SCOPE_ALL : SCOPE_ASSIGNED) : requestedScope;
        int enabled = normalizeEnabled(request.getEnabled(), 1);
        if (userAdminMapper.findByUsername(username) != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在: " + username);
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRealName(normalizeRealName(request.getRealName()));
        user.setRoleCode(role);
        user.setDataScope(scope);
        user.setEnabled(enabled);
        user.setStatus(enabled);
        try {
            userAdminMapper.insertUser(user);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在: " + username);
        }
        return toDto(user);
    }

    public AdminUserDto updateUser(Long id, SaveUserRequest request) {
        requireRequest(request);
        SysUser existing = requireUser(id);
        String currentRole = resolveStoredRole(existing);
        int currentEnabled = resolveEnabled(existing);
        String newRole = request.getRoleCode() == null || request.getRoleCode().isBlank()
                ? currentRole : requireRole(request.getRoleCode());
        int newEnabled = normalizeEnabled(request.getEnabled(), currentEnabled);
        String requestedScope = normalizeScope(request.getDataScope());
        String newScope = requestedScope == null ? resolveStoredScope(existing) : requestedScope;

        UserPrincipal current = RequestContext.get();
        if (current != null && current.id() != null && current.id().equals(id)
                && (newEnabled == 0 || !ROLE_ADMIN.equals(newRole))) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不可禁用或降级当前登录账号");
        }
        boolean wasEnabledAdmin = ROLE_ADMIN.equals(currentRole) && currentEnabled == 1;
        boolean stillEnabledAdmin = ROLE_ADMIN.equals(newRole) && newEnabled == 1;
        if (wasEnabledAdmin && !stillEnabledAdmin && userAdminMapper.countEnabledAdmins() <= 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "系统至少保留一个启用中的管理员账号");
        }

        if (request.getRealName() != null) {
            existing.setRealName(normalizeRealName(request.getRealName()));
        }
        existing.setRoleCode(newRole);
        existing.setDataScope(newScope);
        existing.setEnabled(newEnabled);
        existing.setStatus(newEnabled);
        userAdminMapper.updateUser(existing);
        portfolioAccessPolicy.evictUserCache(id);
        return toDto(existing);
    }

    public void resetPassword(Long id, ResetPasswordRequest request) {
        requireRequest(request);
        requireUser(id);
        String password = requirePassword(request.getPassword());
        userAdminMapper.updatePassword(id, passwordEncoder.encode(password));
        portfolioAccessPolicy.evictUserCache(id);
    }

    public UserPortfolioAuthRequest getUserPortfolios(Long id) {
        SysUser existing = requireUser(id);
        List<String> portIds = userAdminMapper.findPortIdsByUserId(id);
        UserPortfolioAuthRequest response = new UserPortfolioAuthRequest();
        response.setDataScope(resolveStoredScope(existing));
        response.setPortIds(portIds == null ? List.of() : List.copyOf(portIds));
        return response;
    }

    @Transactional
    public UserPortfolioAuthRequest saveUserPortfolios(Long id, UserPortfolioAuthRequest request) {
        requireRequest(request);
        requireUser(id);
        String scope = normalizeScope(request.getDataScope());
        if (scope == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据范围不能为空");
        }
        List<String> portIds = normalizePortIds(request.getPortIds());
        userAdminMapper.updateDataScope(id, scope);
        userAdminMapper.deleteUserPortfolios(id);
        for (String portId : portIds) {
            userAdminMapper.insertUserPortfolio(id, portId);
        }
        portfolioAccessPolicy.evictUserCache(id);
        UserPortfolioAuthRequest response = new UserPortfolioAuthRequest();
        response.setDataScope(scope);
        response.setPortIds(portIds);
        return response;
    }

    private SysUser requireUser(Long id) {
        SysUser user = id == null ? null : userAdminMapper.findById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在: " + id);
        }
        return user;
    }

    private void requireRequest(Object request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
    }

    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, message);
        }
        return value.trim();
    }

    private String requirePassword(String password) {
        String value = requireText(password, "密码不能为空");
        if (value.length() < MIN_PASSWORD_LENGTH || value.length() > MAX_PASSWORD_LENGTH) {
            throw new BizException(ErrorCode.BAD_REQUEST, "密码长度需在 6 到 64 之间");
        }
        return value;
    }

    private String requireRole(String rawRole) {
        String role = rawRole.trim().toUpperCase(Locale.ROOT);
        if (!ROLE_ADMIN.equals(role) && !ROLE_USER.equals(role)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "roleCode 仅允许 ADMIN 或 USER");
        }
        return role;
    }

    private String normalizeScope(String rawScope) {
        if (rawScope == null || rawScope.isBlank()) {
            return null;
        }
        String scope = rawScope.trim().toUpperCase(Locale.ROOT);
        if ("CUSTOM".equals(scope)) {
            return SCOPE_ASSIGNED;
        }
        if (!SCOPE_ALL.equals(scope) && !SCOPE_ASSIGNED.equals(scope)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "dataScope 仅允许 ALL 或 ASSIGNED");
        }
        return scope;
    }

    private Integer requireEnabledFlag(Integer enabled) {
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "enabled 仅允许 0 或 1");
        }
        return enabled;
    }

    private int normalizeEnabled(Integer enabled, int defaultValue) {
        return enabled == null ? defaultValue : requireEnabledFlag(enabled);
    }

    private List<String> normalizePortIds(List<String> portIds) {
        if (portIds == null || portIds.isEmpty()) {
            return List.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String portId : portIds) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "授权组合不能包含空值");
            }
            String trimmed = portId.trim();
            if (trimmed.length() > 64) {
                throw new BizException(ErrorCode.BAD_REQUEST, "组合ID长度不能超过 64");
            }
            normalized.add(trimmed);
        }
        if (normalized.size() > MAX_PORTFOLIOS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "授权组合数量不能超过 500");
        }
        return List.copyOf(normalized);
    }

    private String normalizeRealName(String realName) {
        if (realName == null || realName.isBlank()) {
            return null;
        }
        return realName.trim();
    }

    private String resolveStoredRole(SysUser user) {
        if (user.getRoleCode() == null || user.getRoleCode().isBlank()) {
            return ROLE_USER;
        }
        return user.getRoleCode().trim().toUpperCase(Locale.ROOT);
    }

    private int resolveEnabled(SysUser user) {
        if (user.getEnabled() != null) {
            return user.getEnabled();
        }
        return user.getStatus() == null ? 1 : user.getStatus();
    }

    private String resolveStoredScope(SysUser user) {
        String normalized = normalizeScope(user.getDataScope());
        if (normalized != null) {
            return normalized;
        }
        return ROLE_ADMIN.equals(resolveStoredRole(user)) ? SCOPE_ALL : SCOPE_ASSIGNED;
    }

    private AdminUserDto toDto(SysUser user) {
        AdminUserDto dto = new AdminUserDto();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setRealName(user.getRealName());
        dto.setRoleCode(resolveStoredRole(user));
        dto.setDataScope(resolveStoredScope(user));
        dto.setEnabled(resolveEnabled(user));
        dto.setCreatedAt(user.getCreatedAt());
        dto.setUpdatedAt(user.getUpdatedAt());
        return dto;
    }
}
