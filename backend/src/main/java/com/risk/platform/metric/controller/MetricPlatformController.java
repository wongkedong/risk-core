package com.risk.platform.metric.controller;

import com.risk.common.Result;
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

    public MetricPlatformController(MetricTemplateService metricTemplateService) {
        this.metricTemplateService = metricTemplateService;
    }

    @GetMapping("/catalog")
    public Result<List<MetricDefDto>> getCatalog(@RequestParam("moduleKey") String moduleKey) {
        return Result.ok(metricTemplateService.getCatalog(moduleKey));
    }

    @PostMapping("/refresh")
    public Result<MetricRefreshResultDto> refresh() {
        return Result.ok(metricTemplateService.refreshCatalog());
    }

    @GetMapping("/templates")
    public Result<List<MetricTemplateDto>> listTemplates(@RequestParam("moduleKey") String moduleKey) {
        return Result.ok(metricTemplateService.listTemplates(moduleKey));
    }

    @PostMapping("/templates")
    public Result<MetricTemplateDto> createTemplate(@Valid @RequestBody SaveMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.createTemplate(request));
    }

    @PutMapping("/templates/{id}")
    public Result<MetricTemplateDto> updateTemplate(@PathVariable("id") Long id,
                                                    @Valid @RequestBody SaveMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.updateTemplate(id, request));
    }

    @DeleteMapping("/templates/{id}")
    public Result<Void> deleteTemplate(@PathVariable("id") Long id) {
        metricTemplateService.deleteTemplate(id);
        return Result.ok();
    }

    @PostMapping("/templates/{id}/copy")
    public Result<MetricTemplateDto> copyTemplate(@PathVariable("id") Long id,
                                                  @Valid @RequestBody CopyMetricTemplateRequest request) {
        return Result.ok(metricTemplateService.copyTemplate(id, request));
    }

    @PutMapping("/templates/{id}/default")
    public Result<Void> setDefaultTemplate(@PathVariable("id") Long id) {
        metricTemplateService.setDefaultTemplate(id);
        return Result.ok();
    }
}
