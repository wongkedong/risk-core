package com.risk.platform.metric.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.metric.dto.AdminMetricDto;
import com.risk.platform.metric.dto.CkColumnInfoDto;
import com.risk.platform.metric.dto.CkTableInfoDto;
import com.risk.platform.metric.dto.MetricTemplateDto;
import com.risk.platform.metric.dto.SaveAdminMetricRequest;
import com.risk.platform.metric.dto.SaveSystemTemplateRequest;
import com.risk.platform.metric.service.MetricAdminService;
import com.risk.platform.metric.service.SystemTemplateAdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端指标库与 SYSTEM 预置模板接口：/api/admin/**（全部仅 ADMIN）。
 */
@RestController
public class MetricAdminController {

    private final MetricAdminService metricAdminService;
    private final SystemTemplateAdminService systemTemplateAdminService;
    private final AdminAccessPolicy adminAccessPolicy;

    public MetricAdminController(MetricAdminService metricAdminService,
                                 SystemTemplateAdminService systemTemplateAdminService,
                                 AdminAccessPolicy adminAccessPolicy) {
        this.metricAdminService = metricAdminService;
        this.systemTemplateAdminService = systemTemplateAdminService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/api/admin/metrics/ck-tables")
    public Result<List<CkTableInfoDto>> listCkTables() {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricAdminService.listCkTables());
    }

    @GetMapping("/api/admin/metrics/ck-tables/{tableName}/columns")
    public Result<List<CkColumnInfoDto>> listTableColumns(@PathVariable("tableName") String tableName) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricAdminService.listTableColumns(tableName));
    }

    @GetMapping("/api/admin/metrics")
    public Result<List<AdminMetricDto>> listMetrics() {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricAdminService.listAdminMetrics());
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新增指标")
    @PostMapping("/api/admin/metrics")
    public Result<AdminMetricDto> createMetric(@Valid @RequestBody SaveAdminMetricRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricAdminService.createMetric(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改指标")
    @PutMapping("/api/admin/metrics/{metricCode}")
    public Result<AdminMetricDto> updateMetric(@PathVariable("metricCode") String metricCode,
                                               @Valid @RequestBody SaveAdminMetricRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricAdminService.updateMetric(metricCode, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "删除指标")
    @DeleteMapping("/api/admin/metrics/{metricCode}")
    public Result<Void> deleteMetric(@PathVariable("metricCode") String metricCode) {
        adminAccessPolicy.assertAdmin();
        metricAdminService.deleteMetric(metricCode);
        return Result.ok();
    }

    @GetMapping("/api/admin/system-templates")
    public Result<List<MetricTemplateDto>> listSystemTemplates(
            @RequestParam("moduleKey") String moduleKey) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(systemTemplateAdminService.listSystemTemplates(moduleKey));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新增系统模板")
    @PostMapping("/api/admin/system-templates")
    public Result<MetricTemplateDto> createSystemTemplate(
            @Valid @RequestBody SaveSystemTemplateRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(systemTemplateAdminService.createSystemTemplate(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改系统模板")
    @PutMapping("/api/admin/system-templates/{id}")
    public Result<MetricTemplateDto> updateSystemTemplate(@PathVariable("id") Long id,
                                                          @Valid @RequestBody SaveSystemTemplateRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(systemTemplateAdminService.updateSystemTemplate(id, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "删除系统模板")
    @DeleteMapping("/api/admin/system-templates/{id}")
    public Result<Void> deleteSystemTemplate(@PathVariable("id") Long id) {
        adminAccessPolicy.assertAdmin();
        systemTemplateAdminService.deleteSystemTemplate(id);
        return Result.ok();
    }
}
