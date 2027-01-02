package com.risk.platform.auth.controller;

import com.risk.common.PageResult;
import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.auth.dto.AdminUserDto;
import com.risk.platform.auth.dto.ResetPasswordRequest;
import com.risk.platform.auth.dto.SaveUserRequest;
import com.risk.platform.auth.dto.UserPortfolioAuthRequest;
import com.risk.platform.auth.service.UserAdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端用户与组合授权接口：/api/admin/users/**（全部仅 ADMIN）。
 */
@RestController
public class UserAdminController {

    private final UserAdminService userAdminService;
    private final AdminAccessPolicy adminAccessPolicy;

    public UserAdminController(UserAdminService userAdminService,
                               AdminAccessPolicy adminAccessPolicy) {
        this.userAdminService = userAdminService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/api/admin/users")
    public Result<PageResult<AdminUserDto>> pageUsers(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "roleCode", required = false) String roleCode,
            @RequestParam(value = "enabled", required = false) Integer enabled,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(userAdminService.pageUsers(keyword, roleCode, enabled, page, size));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新增用户")
    @PostMapping("/api/admin/users")
    public Result<AdminUserDto> createUser(@Valid @RequestBody SaveUserRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(userAdminService.createUser(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改用户")
    @PutMapping("/api/admin/users/{id}")
    public Result<AdminUserDto> updateUser(@PathVariable("id") Long id,
                                           @Valid @RequestBody SaveUserRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(userAdminService.updateUser(id, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "重置用户密码")
    @PutMapping("/api/admin/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable("id") Long id,
                                      @Valid @RequestBody ResetPasswordRequest request) {
        adminAccessPolicy.assertAdmin();
        userAdminService.resetPassword(id, request);
        return Result.ok();
    }

    @GetMapping("/api/admin/users/{id}/portfolios")
    public Result<UserPortfolioAuthRequest> getUserPortfolios(@PathVariable("id") Long id) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(userAdminService.getUserPortfolios(id));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "保存用户组合授权")
    @PutMapping("/api/admin/users/{id}/portfolios")
    public Result<UserPortfolioAuthRequest> saveUserPortfolios(
            @PathVariable("id") Long id,
            @Valid @RequestBody UserPortfolioAuthRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(userAdminService.saveUserPortfolios(id, request));
    }
}
