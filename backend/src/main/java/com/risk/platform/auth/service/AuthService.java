package com.risk.platform.auth.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.dto.LoginRequest;
import com.risk.platform.auth.dto.LoginResponse;
import com.risk.platform.auth.entity.SysUser;
import com.risk.platform.auth.mapper.mysql.SysUserMapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 标准账号密码登录服务（BCrypt 校验 + HS256 JWT 签发）。
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";
    private static final int USER_ENABLED = 1;

    private final SysUserMapper sysUserMapper;
    private final JwtTokenService jwtTokenService;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(SysUserMapper sysUserMapper, JwtTokenService jwtTokenService) {
        this.sysUserMapper = sysUserMapper;
        this.jwtTokenService = jwtTokenService;
    }

    public LoginResponse login(LoginRequest request) {
        SysUser user = sysUserMapper.findByUsername(request.getUsername());
        if (user == null || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!isEnabled(user)) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已停用");
        }
        UserPrincipal principal = new UserPrincipal(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getRoleCode(),
                user.getDataScope()
        );
        String accessToken = jwtTokenService.generateToken(principal);
        return new LoginResponse(accessToken, TOKEN_TYPE, jwtTokenService.getExpiresInSeconds(), principal);
    }

    public UserPrincipal currentUser() {
        UserPrincipal principal = RequestContext.get();
        if (principal == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return principal;
    }

    private boolean isEnabled(SysUser user) {
        if (user.getEnabled() != null) {
            return user.getEnabled() == USER_ENABLED;
        }
        return user.getStatus() != null && user.getStatus() == USER_ENABLED;
    }
}
