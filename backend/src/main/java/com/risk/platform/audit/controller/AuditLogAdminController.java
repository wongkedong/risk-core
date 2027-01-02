package com.risk.platform.audit.controller;

import com.risk.common.PageResult;
import com.risk.common.Result;
import com.risk.platform.audit.dto.AuditLogDto;
import com.risk.platform.audit.service.AuditLogQueryService;
import com.risk.platform.auth.AdminAccessPolicy;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计日志只读管理接口：GET /api/admin/audit-logs（仅 ADMIN，不提供修改/删除）。
 */
@RestController
public class AuditLogAdminController {

    private final AuditLogQueryService auditLogQueryService;
    private final AdminAccessPolicy adminAccessPolicy;

    public AuditLogAdminController(AuditLogQueryService auditLogQueryService,
                                   AdminAccessPolicy adminAccessPolicy) {
        this.auditLogQueryService = auditLogQueryService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/api/admin/audit-logs")
    public Result<PageResult<AuditLogDto>> pageAuditLogs(
            @RequestParam(value = "startTime", required = false) String startTime,
            @RequestParam(value = "endTime", required = false) String endTime,
            @RequestParam(value = "username", required = false) String username,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "onlySlow", defaultValue = "false") boolean onlySlow,
            @RequestParam(value = "onlyFailed", defaultValue = "false") boolean onlyFailed,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(auditLogQueryService.pageLogs(startTime, endTime, username,
                category, onlySlow, onlyFailed, page, size));
    }
}
