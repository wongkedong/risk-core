package com.risk.platform.metric.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricTemplateDto;
import com.risk.platform.metric.dto.SaveSystemTemplateRequest;
import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import com.risk.platform.metric.mapper.mysql.MetricAdminMapper;
import com.risk.platform.metric.mapper.mysql.MetricTemplateMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理端 SYSTEM 预置模板服务：按模块维护、编码强校验、留底护栏与默认模板唯一切换、写后自动热刷新。
 */
@Service
public class SystemTemplateAdminService {

    private final MetricAdminMapper adminMapper;
    private final MetricTemplateMapper templateMapper;
    private final MetricTemplateService metricTemplateService;

    public SystemTemplateAdminService(MetricAdminMapper adminMapper,
                                      MetricTemplateMapper templateMapper,
                                      MetricTemplateService metricTemplateService) {
        this.adminMapper = adminMapper;
        this.templateMapper = templateMapper;
        this.metricTemplateService = metricTemplateService;
    }

    public List<MetricTemplateDto> listSystemTemplates(String moduleKey) {
        requireKnownModule(moduleKey);
        List<UserMetricTemplateEntity> rows = adminMapper.findSystemTemplates(moduleKey);
        return rows == null ? List.of() : rows.stream()
                .map(e -> MetricTemplateGuard.toDto(e, Integer.valueOf(1).equals(e.getIsSystemDefault())))
                .toList();
    }

    public MetricTemplateDto createSystemTemplate(SaveSystemTemplateRequest request) {
        requireRequest(request);
        String moduleKey = requireKnownModule(request.getModuleKey());
        MetricTemplateGuard.NormalizedCodes codes = validateCodes(moduleKey, request);
        boolean firstTemplate = adminMapper.countSystemTemplates(moduleKey) == 0;
        boolean wantDefault = firstTemplate || Integer.valueOf(1).equals(request.getIsSystemDefault());

        UserMetricTemplateEntity entity = new UserMetricTemplateEntity();
        entity.setModuleKey(moduleKey);
        entity.setTemplateName(request.getTemplateName().trim());
        entity.setScope(MetricTemplateGuard.SCOPE_SYSTEM);
        entity.setOwnerUserId(null);
        entity.setIsSystemDefault(wantDefault ? 1 : 0);
        entity.setMetricCodesJson(MetricTemplateJson.toJson(codes.metricCodes()));
        entity.setTrendMetricCodesJson(MetricTemplateJson.toJson(codes.trendMetricCodes()));
        templateMapper.insertTemplate(entity);
        if (wantDefault) {
            adminMapper.setSystemDefaultExclusive(moduleKey, entity.getId());
        }
        refreshCatalog();
        return MetricTemplateGuard.toDto(entity, wantDefault);
    }

    public MetricTemplateDto updateSystemTemplate(Long templateId, SaveSystemTemplateRequest request) {
        requireRequest(request);
        UserMetricTemplateEntity existing = requireSystemTemplate(templateId);
        String moduleKey = requireKnownModule(request.getModuleKey());
        if (!moduleKey.equals(existing.getModuleKey())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "moduleKey 与模板不一致");
        }
        MetricTemplateGuard.NormalizedCodes codes = validateCodes(moduleKey, request);
        boolean wantDefault = Integer.valueOf(1).equals(request.getIsSystemDefault());
        if (!wantDefault && Integer.valueOf(1).equals(existing.getIsSystemDefault())
                && adminMapper.countSystemDefaults(moduleKey, templateId) == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "该模板是模块唯一默认模板，请先将其他 SYSTEM 模板设为默认后再取消");
        }

        existing.setTemplateName(request.getTemplateName().trim());
        existing.setIsSystemDefault(wantDefault ? 1 : 0);
        existing.setMetricCodesJson(MetricTemplateJson.toJson(codes.metricCodes()));
        existing.setTrendMetricCodesJson(MetricTemplateJson.toJson(codes.trendMetricCodes()));
        adminMapper.updateSystemTemplate(existing);
        if (wantDefault) {
            adminMapper.setSystemDefaultExclusive(moduleKey, templateId);
        }
        refreshCatalog();
        return MetricTemplateGuard.toDto(existing, wantDefault);
    }

    public void deleteSystemTemplate(Long templateId) {
        UserMetricTemplateEntity existing = requireSystemTemplate(templateId);
        String moduleKey = existing.getModuleKey();
        if (adminMapper.countSystemTemplates(moduleKey) <= 1) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "模块 " + moduleKey + " 至少保留一套 SYSTEM 预置模板，禁止删除最后一套");
        }
        if (Integer.valueOf(1).equals(existing.getIsSystemDefault())
                && adminMapper.countSystemDefaults(moduleKey, templateId) == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "该模板是模块唯一默认模板，请先将其他 SYSTEM 模板设为默认后再删除");
        }
        templateMapper.deleteTemplate(templateId);
        templateMapper.deleteDefaultByTemplateId(templateId);
        refreshCatalog();
    }

    private UserMetricTemplateEntity requireSystemTemplate(Long templateId) {
        if (templateId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "templateId 不能为空");
        }
        UserMetricTemplateEntity entity = templateMapper.findById(templateId);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "模板不存在: " + templateId);
        }
        if (!MetricTemplateGuard.SCOPE_SYSTEM.equals(entity.getScope())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅允许维护 SYSTEM 预置模板: " + templateId);
        }
        return entity;
    }

    private void requireRequest(SaveSystemTemplateRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
    }

    private String requireKnownModule(String moduleKey) {
        String normalized = moduleKey == null ? "" : moduleKey.trim();
        if (!MetricGrainPolicy.isKnownModule(normalized)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未授权的模块标识: " + moduleKey);
        }
        return normalized;
    }

    private MetricTemplateGuard.NormalizedCodes validateCodes(String moduleKey,
                                                              SaveSystemTemplateRequest request) {
        Map<String, MetricDefDto> catalog = metricTemplateService.getCatalog(moduleKey).stream()
                .collect(Collectors.toMap(MetricDefDto::metricCode,
                        def -> def, (a, b) -> a, LinkedHashMap::new));
        return MetricTemplateGuard.validateCodes(moduleKey, catalog,
                request.getMetricCodes(), request.getTrendMetricCodes());
    }

    private void refreshCatalog() {
        metricTemplateService.refreshCatalog();
    }
}
