package com.risk.platform.metric.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.metric.dto.*;
import com.risk.platform.metric.entity.*;
import com.risk.platform.metric.mapper.mysql.MetricMetadataMapper;
import com.risk.platform.metric.mapper.mysql.MetricTemplateMapper;
import com.risk.platform.metric.projector.CkColumnValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 模块无关指标目录与模板服务：白名单校验、权限隔离、默认模板解析与目录热刷新。
 */
@Service
public class MetricTemplateService {

    public static final int MAX_TREND_METRICS = 6;
    public static final int MIN_VISIBLE_METRICS = 1;

    private final MetricCatalogCache catalogCache;
    private final MetricTemplateMapper templateMapper;
    private final CkColumnValidator columnValidator;

    @Autowired
    public MetricTemplateService(MetricMetadataMapper metadataMapper, MetricTemplateMapper templateMapper,
                                 CkColumnValidator columnValidator) {
        this.catalogCache = new MetricCatalogCache(metadataMapper);
        this.templateMapper = templateMapper;
        this.columnValidator = columnValidator;
    }

    public List<MetricDefDto> getCatalog(String moduleKey) {
        requireModuleKey(moduleKey);
        return catalogCache.getCatalog(moduleKey);
    }

    /** 热刷新目录缓存并触发 CkColumnValidator 重新校验物理绑定。 */
    public MetricRefreshResultDto refreshCatalog() {
        catalogCache.invalidateAll();
        if (columnValidator != null) {
            columnValidator.refresh();
        }
        List<MetaMetricEntity> rows = catalogCache.findAllEnabled();
        MetricRefreshResultDto columnResult = columnValidator == null ? null : columnValidator.validateMetrics(rows);
        return MetricGrainPolicy.mergeRefreshResult(rows, columnResult);
    }

    public List<MetricTemplateDto> listTemplates(String moduleKey) {
        Long userId = requireLogin().id();
        requireModuleKey(moduleKey);
        Long defaultId = templateMapper.findDefaultTemplateId(userId, moduleKey);
        List<UserMetricTemplateEntity> rows = templateMapper.findVisibleTemplates(moduleKey, userId);
        if (rows == null) return List.of();
        return rows.stream()
                .sorted(Comparator.comparingInt((UserMetricTemplateEntity e) ->
                                MetricTemplateGuard.SCOPE_SYSTEM.equals(e.getScope()) ? 0 : 1)
                        .thenComparing(UserMetricTemplateEntity::getId))
                .map(e -> MetricTemplateGuard.toDto(e, Objects.equals(e.getId(), defaultId)))
                .toList();
    }

    public MetricTemplateDto createTemplate(SaveMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        UserPrincipal principal = requireLogin();
        String moduleKey = requireModuleKey(request.getModuleKey());
        String templateName = requireTemplateName(request.getTemplateName());
        MetricTemplateGuard.NormalizedCodes codes = validateCodes(moduleKey, request);

        UserMetricTemplateEntity entity = new UserMetricTemplateEntity();
        entity.setModuleKey(moduleKey);
        entity.setTemplateName(templateName);
        entity.setScope(MetricTemplateGuard.SCOPE_PRIVATE);
        entity.setOwnerUserId(principal.id());
        entity.setIsSystemDefault(0);
        entity.setMetricCodesJson(MetricTemplateJson.toJson(codes.metricCodes()));
        entity.setTrendMetricCodesJson(MetricTemplateJson.toJson(codes.trendMetricCodes()));
        templateMapper.insertTemplate(entity);
        return MetricTemplateGuard.toDto(entity, false);
    }

    public MetricTemplateDto updateTemplate(Long templateId, SaveMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        Long userId = requireLogin().id();
        UserMetricTemplateEntity existing =
                MetricTemplateGuard.requireOwnPrivate(templateMapper, templateId, userId);
        String moduleKey = requireModuleKey(request.getModuleKey());
        if (!moduleKey.equals(existing.getModuleKey())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "moduleKey 与模板不一致");
        }
        String templateName = requireTemplateName(request.getTemplateName());
        MetricTemplateGuard.NormalizedCodes codes = validateCodes(moduleKey, request);

        existing.setTemplateName(templateName);
        existing.setMetricCodesJson(MetricTemplateJson.toJson(codes.metricCodes()));
        existing.setTrendMetricCodesJson(MetricTemplateJson.toJson(codes.trendMetricCodes()));
        templateMapper.updateTemplate(existing);
        Long defaultId = templateMapper.findDefaultTemplateId(userId, existing.getModuleKey());
        return MetricTemplateGuard.toDto(existing, Objects.equals(existing.getId(), defaultId));
    }

    public void deleteTemplate(Long templateId) {
        Long userId = requireLogin().id();
        MetricTemplateGuard.requireOwnPrivate(templateMapper, templateId, userId);
        templateMapper.deleteTemplate(templateId);
        templateMapper.deleteDefaultByTemplateId(templateId);
    }

    public MetricTemplateDto copyTemplate(Long templateId, CopyMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        Long userId = requireLogin().id();
        UserMetricTemplateEntity source = MetricTemplateGuard.requireVisible(templateMapper, templateId, userId);
        String templateName = requireTemplateName(request.getTemplateName());
        MetricTemplateGuard.NormalizedCodes codes = MetricTemplateGuard.validateCodes(source.getModuleKey(),
                catalogMap(source.getModuleKey()),
                MetricTemplateJson.parseCodes(source.getMetricCodesJson()),
                MetricTemplateJson.parseCodes(source.getTrendMetricCodesJson()));

        UserMetricTemplateEntity copy = new UserMetricTemplateEntity();
        copy.setModuleKey(source.getModuleKey());
        copy.setTemplateName(templateName);
        copy.setScope(MetricTemplateGuard.SCOPE_PRIVATE);
        copy.setOwnerUserId(userId);
        copy.setIsSystemDefault(0);
        copy.setMetricCodesJson(MetricTemplateJson.toJson(codes.metricCodes()));
        copy.setTrendMetricCodesJson(MetricTemplateJson.toJson(codes.trendMetricCodes()));
        templateMapper.insertTemplate(copy);
        return MetricTemplateGuard.toDto(copy, false);
    }

    public void setDefaultTemplate(Long templateId) {
        Long userId = requireLogin().id();
        UserMetricTemplateEntity entity = MetricTemplateGuard.requireVisible(templateMapper, templateId, userId);
        templateMapper.upsertDefault(userId, entity.getModuleKey(), templateId);
    }

    /** 供 analytics/* 调用：templateId 为空时按“个人默认 → 系统默认”解析。 */
    public ResolvedTemplate resolveTemplate(String moduleKey, Long templateId) {
        Long userId = requireLogin().id();
        requireModuleKey(moduleKey);
        UserMetricTemplateEntity entity;
        if (templateId != null) {
            entity = MetricTemplateGuard.requireVisible(templateMapper, templateId, userId);
            if (!moduleKey.equals(entity.getModuleKey())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "模板不属于当前模块");
            }
        } else {
            entity = MetricTemplateGuard.resolveDefaultTemplate(templateMapper, moduleKey, userId);
        }
        Map<String, MetricDefDto> catalog = catalogMap(moduleKey);
        List<MetricDefDto> metricDefs = MetricTemplateJson.parseCodes(entity.getMetricCodesJson()).stream()
                .map(catalog::get).filter(Objects::nonNull).toList();
        Set<String> visibleCodes = metricDefs.stream()
                .map(MetricDefDto::metricCode).collect(Collectors.toSet());
        List<MetricDefDto> trendDefs = MetricTemplateJson.parseCodes(entity.getTrendMetricCodesJson()).stream()
                .map(catalog::get)
                .filter(d -> d != null && visibleCodes.contains(d.metricCode())
                        && MetricTemplateGuard.isTrendCapable(d))
                .toList();
        List<String> sourceGroups = metricDefs.stream()
                .map(MetricDefDto::sourceGroup).distinct().toList();
        return new ResolvedTemplate(entity.getId(), entity.getTemplateName(),
                metricDefs, trendDefs, sourceGroups);
    }

    private MetricTemplateGuard.NormalizedCodes validateCodes(String moduleKey, SaveMetricTemplateRequest request) {
        return MetricTemplateGuard.validateCodes(moduleKey, catalogMap(moduleKey),
                request.getMetricCodes(), request.getTrendMetricCodes());
    }

    private Map<String, MetricDefDto> catalogMap(String moduleKey) {
        return getCatalog(moduleKey).stream().collect(
                Collectors.toMap(MetricDefDto::metricCode, d -> d, (a, b) -> a, LinkedHashMap::new));
    }

    private UserPrincipal requireLogin() {
        UserPrincipal principal = RequestContext.get();
        if (principal == null) throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        return principal;
    }

    private String requireModuleKey(String moduleKey) {
        if (moduleKey == null || moduleKey.isBlank()) throw new BizException(ErrorCode.BAD_REQUEST, "moduleKey 不能为空");
        return moduleKey.trim();
    }

    private String requireTemplateName(String templateName) {
        if (templateName == null || templateName.isBlank() || templateName.trim().length() > 64) {
            throw new BizException(ErrorCode.BAD_REQUEST, "templateName 长度必须在 1~64 字符之间");
        }
        return templateName.trim();
    }
}
