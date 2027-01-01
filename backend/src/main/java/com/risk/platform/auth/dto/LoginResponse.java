package com.risk.platform.auth.dto;

import com.risk.common.UserPrincipal;

/**
 * 登录响应出参。
 */
public class LoginResponse {

    private final String accessToken;
    private final String tokenType;
    private final long expiresIn;
    private final UserPrincipal user;

    public LoginResponse(String accessToken, String tokenType, long expiresIn, UserPrincipal user) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.expiresIn = expiresIn;
        this.user = user;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public UserPrincipal getUser() {
        return user;
    }
}
