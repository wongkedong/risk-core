package com.risk.platform.metric.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricTemplateDto;
import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import com.risk.platform.metric.mapper.mysql.MetricTemplateMapper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 模板实体访问守卫、指标编码校验与 DTO 映射（供 MetricTemplateService 编排的包内纯函数）。
 */
final class MetricTemplateGuard {

    static final String SCOPE_SYSTEM = "SYSTEM";
    static final String SCOPE_PRIVATE = "PRIVATE";

    private MetricTemplateGuard() {
    }

    record NormalizedCodes(List<String> metricCodes, List<String> trendMetricCodes) {
    }

    static UserMetricTemplateEntity requireOwnPrivate(MetricTemplateMapper mapper,
            Long templateId, Long userId) {
        UserMetricTemplateEntity entity = requireTemplateExists(mapper, templateId);
        if (!SCOPE_PRIVATE.equals(entity.getScope()) || !Objects.equals(entity.getOwnerUserId(), userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权修改或删除该模板");
        }
        return entity;
    }

    static UserMetricTemplateEntity requireVisible(MetricTemplateMapper mapper,
            Long templateId, Long userId) {
        UserMetricTemplateEntity entity = requireTemplateExists(mapper, templateId);
        if (!isVisible(entity, userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该模板");
        }
        return entity;
    }

    static boolean isVisible(UserMetricTemplateEntity entity, Long userId) {
        return SCOPE_SYSTEM.equals(entity.getScope())
                || (SCOPE_PRIVATE.equals(entity.getScope()) && Objects.equals(entity.getOwnerUserId(), userId));
    }

    static UserMetricTemplateEntity requireTemplateExists(MetricTemplateMapper mapper, Long templateId) {
        if (templateId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "templateId 不能为空");
        }
        UserMetricTemplateEntity entity = mapper.findById(templateId);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "模板不存在: " + templateId);
        }
        return entity;
    }

    /** 按“个人默认 → 系统默认”顺序解析模块默认模板。 */
    static UserMetricTemplateEntity resolveDefaultTemplate(MetricTemplateMapper mapper,
            String moduleKey, Long userId) {
        Long defaultId = mapper.findDefaultTemplateId(userId, moduleKey);
        if (defaultId != null) {
            UserMetricTemplateEntity personal = mapper.findById(defaultId);
            if (personal != null && moduleKey.equals(personal.getModuleKey())
                    && isVisible(personal, userId)) {
                return personal;
            }
        }
        List<UserMetricTemplateEntity> rows = mapper.findVisibleTemplates(moduleKey, userId);
        if (rows != null) {
            return rows.stream()
                    .filter(e -> SCOPE_SYSTEM.equals(e.getScope())
                            && Integer.valueOf(1).equals(e.getIsSystemDefault()))
                    .findFirst()
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "未找到模块默认模板: " + moduleKey));
        }
        throw new BizException(ErrorCode.NOT_FOUND, "未找到模块默认模板: " + moduleKey);
    }

    static NormalizedCodes validateCodes(String moduleKey, Map<String, MetricDefDto> catalog,
            List<String> metricCodes, List<String> trendCodes) {
        if (metricCodes == null || metricCodes.size() < MetricTemplateService.MIN_VISIBLE_METRICS) {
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
        if (rawTrends.size() > MetricTemplateService.MAX_TREND_METRICS) {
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

    static boolean isTrendCapable(MetricDefDto def) {
        return def != null && Integer.valueOf(1).equals(def.trendCapable());
    }

    private static List<String> dedup(List<String> codes) {
        return new ArrayList<>(new LinkedHashSet<>(codes));
    }

    static MetricTemplateDto toDto(UserMetricTemplateEntity e, boolean isDefault) {
        return new MetricTemplateDto(e.getId(), e.getModuleKey(), e.getTemplateName(), e.getScope(),
                e.getOwnerUserId(), isDefault, MetricTemplateJson.parseCodes(e.getMetricCodesJson()),
                MetricTemplateJson.parseCodes(e.getTrendMetricCodesJson()));
    }
}
