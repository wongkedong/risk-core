package com.risk.platform.auth.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.dto.LoginRequest;
import com.risk.platform.auth.dto.LoginResponse;
import com.risk.platform.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口：POST /api/auth/login、GET /api/auth/me。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @AuditLog(category = AuditCategory.AUTH, action = "登录")
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    @GetMapping("/me")
    public Result<UserPrincipal> me() {
        return Result.ok(authService.currentUser());
    }
}
