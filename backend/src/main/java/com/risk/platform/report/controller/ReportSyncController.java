package com.risk.platform.report.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyRequest;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyResultDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncDiffItemDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncExportRequest;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncPackageDto;
import com.risk.platform.report.sync.ReportSyncService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端台账配置同步接口：/api/admin/reports/sync/**（全部仅 ADMIN）。
 */
@RestController
public class ReportSyncController {

    private final ReportSyncService reportSyncService;
    private final AdminAccessPolicy adminAccessPolicy;

    public ReportSyncController(ReportSyncService reportSyncService,
                                AdminAccessPolicy adminAccessPolicy) {
        this.reportSyncService = reportSyncService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "导出台账配置")
    @PostMapping("/api/admin/reports/sync/export")
    public Result<ReportSyncPackageDto> exportConfigs(
            @RequestBody ReportSyncExportRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportSyncService.exportConfigs(
                request == null ? null : request.reportCodes()));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "预检台账配置同步")
    @PostMapping("/api/admin/reports/sync/preview")
    public Result<List<ReportSyncDiffItemDto>> preview(
            @RequestBody ReportSyncPackageDto reportPackage) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportSyncService.preview(reportPackage));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "导入台账配置草稿")
    @PostMapping("/api/admin/reports/sync/apply")
    public Result<ReportSyncApplyResultDto> apply(@RequestBody ReportSyncApplyRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportSyncService.apply(request));
    }
}
