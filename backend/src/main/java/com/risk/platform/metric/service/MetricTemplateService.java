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

    private static final String SCOPE_SYSTEM = "SYSTEM";
    private static final String SCOPE_PRIVATE = "PRIVATE";

    private final MetricCatalogCache catalogCache;
    private final MetricTemplateMapper templateMapper;
    private final CkColumnValidator columnValidator;

    public MetricTemplateService(MetricMetadataMapper metadataMapper, MetricTemplateMapper templateMapper) {
        this(metadataMapper, templateMapper, null);
    }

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
                                SCOPE_SYSTEM.equals(e.getScope()) ? 0 : 1)
                        .thenComparing(UserMetricTemplateEntity::getId))
                .map(e -> toDto(e, Objects.equals(e.getId(), defaultId)))
                .toList();
    }

    public MetricTemplateDto createTemplate(SaveMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        UserPrincipal principal = requireLogin();
        String moduleKey = requireModuleKey(request.getModuleKey());
        String templateName = requireTemplateName(request.getTemplateName());
        NormalizedCodes codes = validateCodes(moduleKey, request.getMetricCodes(), request.getTrendMetricCodes());

        UserMetricTemplateEntity entity = new UserMetricTemplateEntity();
        entity.setModuleKey(moduleKey);
        entity.setTemplateName(templateName);
        entity.setScope(SCOPE_PRIVATE);
        entity.setOwnerUserId(principal.id());
        entity.setIsSystemDefault(0);
        entity.setMetricCodesJson(toJson(codes.metricCodes()));
        entity.setTrendMetricCodesJson(toJson(codes.trendMetricCodes()));
        templateMapper.insertTemplate(entity);
        return toDto(entity, false);
    }

    public MetricTemplateDto updateTemplate(Long templateId, SaveMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        Long userId = requireLogin().id();
        UserMetricTemplateEntity existing = requireOwnPrivate(templateId, userId);
        String moduleKey = requireModuleKey(request.getModuleKey());
        if (!moduleKey.equals(existing.getModuleKey())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "moduleKey 与模板不一致");
        }
        String templateName = requireTemplateName(request.getTemplateName());
        NormalizedCodes codes = validateCodes(moduleKey, request.getMetricCodes(), request.getTrendMetricCodes());

        existing.setTemplateName(templateName);
        existing.setMetricCodesJson(toJson(codes.metricCodes()));
        existing.setTrendMetricCodesJson(toJson(codes.trendMetricCodes()));
        templateMapper.updateTemplate(existing);
        Long defaultId = templateMapper.findDefaultTemplateId(userId, existing.getModuleKey());
        return toDto(existing, Objects.equals(existing.getId(), defaultId));
    }

    public void deleteTemplate(Long templateId) {
        Long userId = requireLogin().id();
        requireOwnPrivate(templateId, userId);
        templateMapper.deleteTemplate(templateId);
        templateMapper.deleteDefaultByTemplateId(templateId);
    }

    public MetricTemplateDto copyTemplate(Long templateId, CopyMetricTemplateRequest request) {
        if (request == null) throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        Long userId = requireLogin().id();
        UserMetricTemplateEntity source = requireVisible(templateId, userId);
        String templateName = requireTemplateName(request.getTemplateName());
        NormalizedCodes codes = validateCodes(source.getModuleKey(),
                parseCodes(source.getMetricCodesJson()), parseCodes(source.getTrendMetricCodesJson()));

        UserMetricTemplateEntity copy = new UserMetricTemplateEntity();
        copy.setModuleKey(source.getModuleKey());
        copy.setTemplateName(templateName);
        copy.setScope(SCOPE_PRIVATE);
        copy.setOwnerUserId(userId);
        copy.setIsSystemDefault(0);
        copy.setMetricCodesJson(toJson(codes.metricCodes()));
        copy.setTrendMetricCodesJson(toJson(codes.trendMetricCodes()));
        templateMapper.insertTemplate(copy);
        return toDto(copy, false);
    }

    public void setDefaultTemplate(Long templateId) {
        Long userId = requireLogin().id();
        UserMetricTemplateEntity entity = requireVisible(templateId, userId);
        templateMapper.upsertDefault(userId, entity.getModuleKey(), templateId);
    }

    /** 供 analytics/* 调用：templateId 为空时按“个人默认 → 系统默认”解析。 */
    public ResolvedTemplate resolveTemplate(String moduleKey, Long templateId) {
        Long userId = requireLogin().id();
        requireModuleKey(moduleKey);
        UserMetricTemplateEntity entity;
        if (templateId != null) {
            entity = requireVisible(templateId, userId);
            if (!moduleKey.equals(entity.getModuleKey())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "模板不属于当前模块");
            }
        } else {
            entity = resolveDefaultTemplate(moduleKey, userId);
        }
        Map<String, MetricDefDto> catalog = catalogMap(moduleKey);
        List<MetricDefDto> metricDefs = parseCodes(entity.getMetricCodesJson()).stream()
                .map(catalog::get).filter(Objects::nonNull).toList();
        Set<String> visibleCodes = metricDefs.stream()
                .map(MetricDefDto::metricCode).collect(Collectors.toSet());
        List<MetricDefDto> trendDefs = parseCodes(entity.getTrendMetricCodesJson()).stream()
                .map(catalog::get)
                .filter(d -> d != null && visibleCodes.contains(d.metricCode()) && isTrendCapable(d))
                .toList();
        List<String> sourceGroups = metricDefs.stream()
                .map(MetricDefDto::sourceGroup).distinct().toList();
        return new ResolvedTemplate(entity.getId(), entity.getTemplateName(),
                metricDefs, trendDefs, sourceGroups);
    }

    private UserMetricTemplateEntity resolveDefaultTemplate(String moduleKey, Long userId) {
        Long defaultId = templateMapper.findDefaultTemplateId(userId, moduleKey);
        if (defaultId != null) {
            UserMetricTemplateEntity personal = templateMapper.findById(defaultId);
            if (personal != null && moduleKey.equals(personal.getModuleKey()) && isVisible(personal, userId)) {
                return personal;
            }
        }
        List<UserMetricTemplateEntity> rows = templateMapper.findVisibleTemplates(moduleKey, userId);
        if (rows != null) {
            return rows.stream()
                    .filter(e -> SCOPE_SYSTEM.equals(e.getScope())
                            && Integer.valueOf(1).equals(e.getIsSystemDefault()))
                    .findFirst()
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "未找到模块默认模板: " + moduleKey));
        }
        throw new BizException(ErrorCode.NOT_FOUND, "未找到模块默认模板: " + moduleKey);
    }

    private NormalizedCodes validateCodes(String moduleKey, List<String> metricCodes, List<String> trendCodes) {
        Map<String, MetricDefDto> catalog = catalogMap(moduleKey);
        if (metricCodes == null || metricCodes.size() < MIN_VISIBLE_METRICS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "metricCodes 至少选择 1 个指标");
        }
        List<String> normalized = dedup(metricCodes);
        for (String code : normalized) {
            if (!catalog.containsKey(code)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "未授权的指标编码: " + code);
            }
            if (!MetricGrainPolicy.isAllowedForModule(moduleKey, catalog.get(code).entityGrain())) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "指标粒度不适用于当前模块: " + code);
            }
        }
        List<String> rawTrends = trendCodes == null ? List.of() : trendCodes;
        if (rawTrends.size() > MAX_TREND_METRICS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "趋势指标最多 6 个");
        }
        List<String> normalizedTrends = dedup(rawTrends);
        for (String code : normalizedTrends) {
            if (!normalized.contains(code)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "趋势指标必须在展示指标中: " + code);
            }
            if (!isTrendCapable(catalog.get(code))) {
                throw new BizException(ErrorCode.BAD_REQUEST, "指标不支持趋势: " + code);
            }
        }
        return new NormalizedCodes(normalized, normalizedTrends);
    }

    private Map<String, MetricDefDto> catalogMap(String moduleKey) {
        return getCatalog(moduleKey).stream().collect(
                Collectors.toMap(MetricDefDto::metricCode, d -> d, (a, b) -> a, LinkedHashMap::new));
    }

    private UserMetricTemplateEntity requireOwnPrivate(Long templateId, Long userId) {
        UserMetricTemplateEntity entity = requireTemplateExists(templateId);
        if (!SCOPE_PRIVATE.equals(entity.getScope()) || !Objects.equals(entity.getOwnerUserId(), userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权修改或删除该模板");
        }
        return entity;
    }

    private UserMetricTemplateEntity requireVisible(Long templateId, Long userId) {
        UserMetricTemplateEntity entity = requireTemplateExists(templateId);
        if (!isVisible(entity, userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该模板");
        }
        return entity;
    }

    private boolean isVisible(UserMetricTemplateEntity entity, Long userId) {
        return SCOPE_SYSTEM.equals(entity.getScope())
                || (SCOPE_PRIVATE.equals(entity.getScope()) && Objects.equals(entity.getOwnerUserId(), userId));
    }

    private UserMetricTemplateEntity requireTemplateExists(Long templateId) {
        if (templateId == null) throw new BizException(ErrorCode.BAD_REQUEST, "templateId 不能为空");
        UserMetricTemplateEntity entity = templateMapper.findById(templateId);
        if (entity == null) throw new BizException(ErrorCode.NOT_FOUND, "模板不存在: " + templateId);
        return entity;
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

    private boolean isTrendCapable(MetricDefDto def) {
        return def != null && Integer.valueOf(1).equals(def.trendCapable());
    }

    private static List<String> dedup(List<String> codes) {
        return new ArrayList<>(new LinkedHashSet<>(codes));
    }

    private MetricTemplateDto toDto(UserMetricTemplateEntity e, boolean isDefault) {
        return new MetricTemplateDto(e.getId(), e.getModuleKey(), e.getTemplateName(), e.getScope(),
                e.getOwnerUserId(), isDefault, parseCodes(e.getMetricCodesJson()),
                parseCodes(e.getTrendMetricCodesJson()));
    }

    private List<String> parseCodes(String json) {
        return MetricTemplateJson.parseCodes(json);
    }

    private String toJson(List<String> codes) {
        return MetricTemplateJson.toJson(codes);
    }

    private record NormalizedCodes(List<String> metricCodes, List<String> trendMetricCodes) {
    }
}
