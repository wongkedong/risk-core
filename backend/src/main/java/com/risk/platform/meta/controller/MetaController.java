package com.risk.platform.meta.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.dto.SystemContextDto;
import com.risk.platform.meta.dto.UpdatePlatformDateRequest;
import com.risk.platform.meta.service.MetaService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 元数据接口：/api/meta/**（全部需要 JWT）。
 */
@RestController
@RequestMapping("/api/meta")
public class MetaController {

    private final MetaService metaService;
    private final AdminAccessPolicy adminAccessPolicy;

    public MetaController(MetaService metaService, AdminAccessPolicy adminAccessPolicy) {
        this.metaService = metaService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/system-context")
    public Result<SystemContextDto> getSystemContext() {
        return Result.ok(metaService.getSystemContext());
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改平台日")
    @PutMapping("/platform-date")
    public Result<SystemContextDto> updatePlatformDate(@Valid @RequestBody UpdatePlatformDateRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metaService.updatePlatformDate(request.getPlatformDate()));
    }

    @GetMapping("/portfolios")
    public Result<List<PortfolioItemDto>> listPortfolios(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.ok(metaService.listPortfolios(keyword));
    }
}
