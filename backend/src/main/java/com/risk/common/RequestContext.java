package com.risk.common;

/**
 * 请求级用户上下文（ThreadLocal），由 JwtAuthFilter 写入并在 finally 中清理。
 */
public final class RequestContext {

    private static final ThreadLocal<UserPrincipal> CURRENT = new ThreadLocal<>();

    private RequestContext() {
    }

    public static void set(UserPrincipal principal) {
        CURRENT.set(principal);
    }

    public static UserPrincipal get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
