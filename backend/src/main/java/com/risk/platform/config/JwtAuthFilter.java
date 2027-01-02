package com.risk.platform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.Result;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.entity.SysUser;
import com.risk.platform.auth.mapper.mysql.SysUserMapper;
import com.risk.platform.auth.service.JwtTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * JWT 鉴权过滤器：白名单放行，其余请求校验 Bearer Token，
 * 并按数据库最新账号状态刷新启用状态/角色/数据范围后注入 RequestContext。
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String HEALTH_PATH = "/api/health";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final int USER_ENABLED = 1;

    private final JwtTokenService jwtTokenService;
    private final ObjectMapper objectMapper;
    private final SysUserMapper sysUserMapper;

    public JwtAuthFilter(JwtTokenService jwtTokenService, ObjectMapper objectMapper) {
        this(jwtTokenService, objectMapper, null);
    }

    @Autowired
    public JwtAuthFilter(JwtTokenService jwtTokenService, ObjectMapper objectMapper,
                         SysUserMapper sysUserMapper) {
        this.jwtTokenService = jwtTokenService;
        this.objectMapper = objectMapper;
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            if (isWhitelisted(request)) {
                filterChain.doFilter(request, response);
                return;
            }
            String token = resolveToken(request);
            if (token == null) {
                writeUnauthorized(response, "未登录或缺少认证令牌");
                return;
            }
            UserPrincipal principal;
            try {
                principal = jwtTokenService.parseToken(token);
            } catch (Exception ex) {
                writeUnauthorized(response, "登录已过期或令牌无效");
                return;
            }
            if (sysUserMapper != null) {
                principal = refreshPrincipal(principal);
                if (principal == null) {
                    writeUnauthorized(response, "账号已停用或不存在");
                    return;
                }
            }
            RequestContext.set(principal);
            filterChain.doFilter(request, response);
        } finally {
            RequestContext.clear();
        }
    }

    private UserPrincipal refreshPrincipal(UserPrincipal tokenPrincipal) {
        if (tokenPrincipal == null || tokenPrincipal.username() == null) {
            return null;
        }
        SysUser user = sysUserMapper.findByUsername(tokenPrincipal.username());
        if (user == null || !isEnabled(user)) {
            return null;
        }
        return new UserPrincipal(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getRoleCode(),
                user.getDataScope()
        );
    }

    private boolean isEnabled(SysUser user) {
        if (user.getEnabled() != null) {
            return user.getEnabled() == USER_ENABLED;
        }
        return user.getStatus() != null && user.getStatus() == USER_ENABLED;
    }

    private boolean isWhitelisted(HttpServletRequest request) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (HttpMethod.OPTIONS.matches(method)) {
            return true;
        }
        if (HttpMethod.POST.matches(method) && LOGIN_PATH.equals(uri)) {
            return true;
        }
        return HttpMethod.GET.matches(method) && HEALTH_PATH.equals(uri);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), Result.fail(ErrorCode.UNAUTHORIZED, message));
    }
}
