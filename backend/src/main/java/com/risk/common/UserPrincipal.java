package com.risk.common;

/**
 * 当前登录用户不可变对象，同时作为 JWT Claims 载荷与 /api/auth/me 返回契约。
 */
public record UserPrincipal(
        Long id,
        String username,
        String realName,
        String roleCode,
        String dataScope
) {
}
