package com.risk.platform.metric.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.metric.dto.CopyMetricTemplateRequest;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricRefreshResultDto;
import com.risk.platform.metric.dto.MetricTemplateDto;
import com.risk.platform.metric.dto.SaveMetricTemplateRequest;
import com.risk.platform.metric.service.MetricTemplateService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模块无关指标目录与模板管理接口：/api/platform/metrics/**（全部需要 JWT）。
 */
@RestController
@RequestMapping("/api/platform/metrics")
public class MetricPlatformController {

    private final MetricTemplateService metricTemplateService;
    private final AdminAccessPolicy adminAccessPolicy;

    public MetricPlatformController(MetricTemplateService metricTemplateService,
                                    AdminAccessPolicy adminAccessPolicy) {
        this.metricTemplateService = metricTemplateService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/catalog")
    public Result<List<MetricDefDto>> getCatalog(@RequestParam("moduleKey") String moduleKey) {
        return Result.ok(metricTemplateService.getCatalog(moduleKey));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "刷新指标目录")
    @PostMapping("/refresh")
    public Result<MetricRefreshResultDto> refresh() {
        adminAccessPolicy.assertAdmin();
        return Result.ok(metricTemplateService.refreshCatalog());
    }

    @GetMapping("/templates")
    public Result<List<MetricTemplateDto>> listTemplates(@RequestParam("moduleKey") String moduleKey) {
        return Result.ok(metricTemplateService.listTemplates(moduleKey));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新增模板")
    @PostMapping("/templates")
    public Result<MetricTemplateDto> createTemplate(@Valid @RequestBody SaveMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.createTemplate(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改模板")
    @PutMapping("/templates/{id}")
    public Result<MetricTemplateDto> updateTemplate(@PathVariable("id") Long id,
                                                    @Valid @RequestBody SaveMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.updateTemplate(id, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "删除模板")
    @DeleteMapping("/templates/{id}")
    public Result<Void> deleteTemplate(@PathVariable("id") Long id) {
        metricTemplateService.deleteTemplate(id);
        return Result.ok();
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "复制模板")
    @PostMapping("/templates/{id}/copy")
    public Result<MetricTemplateDto> copyTemplate(@PathVariable("id") Long id,
                                                  @Valid @RequestBody CopyMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.copyTemplate(id, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "设置默认模板")
    @PutMapping("/templates/{id}/default")
    public Result<Void> setDefaultTemplate(@PathVariable("id") Long id) {
        metricTemplateService.setDefaultTemplate(id);
        return Result.ok();
    }
}
