package com.risk.platform.report.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.report.dto.AdminReportDto;
import com.risk.platform.report.dto.AdminReportDto.ReportVersionDto;
import com.risk.platform.report.dto.AdminReportDto.SaveReportDraftRequest;
import com.risk.platform.report.dto.ReportConfigModels.DryRunResultDto;
import com.risk.platform.report.service.ReportAdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端台账报表接口：/api/admin/reports/**（全部仅 ADMIN，写操作走 ADMIN_WRITE 审计）。
 */
@RestController
public class ReportAdminController {

    private final ReportAdminService reportAdminService;
    private final AdminAccessPolicy adminAccessPolicy;

    public ReportAdminController(ReportAdminService reportAdminService,
                                 AdminAccessPolicy adminAccessPolicy) {
        this.reportAdminService = reportAdminService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "查询台账列表")
    @GetMapping("/api/admin/reports")
    public Result<List<AdminReportDto>> listReports() {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.listReports());
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新建台账草稿")
    @PostMapping("/api/admin/reports")
    public Result<AdminReportDto> createReport(@Valid @RequestBody SaveReportDraftRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.createReport(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "查询台账详情")
    @GetMapping("/api/admin/reports/{reportCode}")
    public Result<AdminReportDto> getReport(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.getReport(reportCode));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "更新台账草稿")
    @PutMapping("/api/admin/reports/{reportCode}")
    public Result<AdminReportDto> updateReport(@PathVariable("reportCode") String reportCode,
                                               @Valid @RequestBody SaveReportDraftRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.updateReport(reportCode, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "删除台账草稿")
    @DeleteMapping("/api/admin/reports/{reportCode}")
    public Result<Void> deleteReport(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        reportAdminService.deleteReport(reportCode);
        return Result.ok();
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "试运行台账")
    @PostMapping("/api/admin/reports/{reportCode}/dry-run")
    public Result<DryRunResultDto> dryRun(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.dryRun(reportCode));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "发布台账")
    @PostMapping("/api/admin/reports/{reportCode}/publish")
    public Result<AdminReportDto> publish(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.publish(reportCode));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "下线台账")
    @PostMapping("/api/admin/reports/{reportCode}/disable")
    public Result<AdminReportDto> disable(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.disable(reportCode));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "查询台账版本历史")
    @GetMapping("/api/admin/reports/{reportCode}/versions")
    public Result<List<ReportVersionDto>> listVersions(@PathVariable("reportCode") String reportCode) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.listVersions(reportCode));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "回滚台账版本")
    @PostMapping("/api/admin/reports/{reportCode}/rollback/{versionNo}")
    public Result<AdminReportDto> rollback(@PathVariable("reportCode") String reportCode,
                                           @PathVariable("versionNo") int versionNo) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(reportAdminService.rollback(reportCode, versionNo));
    }
}
