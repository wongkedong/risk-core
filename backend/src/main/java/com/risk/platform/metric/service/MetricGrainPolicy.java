package com.risk.platform.metric.service;

import com.risk.platform.metric.dto.MetricRefreshResultDto;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.projector.RegisteredCkTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 实体粒度与模块准入白名单：overview -> {PORTFOLIO}，holding -> {HOLDING, ASSET}，trade -> {TRADE, ASSET}。
 */
final class MetricGrainPolicy {

    static final String GRAIN_PORTFOLIO = "PORTFOLIO";
    static final String GRAIN_HOLDING = "HOLDING";
    static final String GRAIN_ASSET = "ASSET";
    static final String GRAIN_TRADE = "TRADE";

    private static final Map<String, Set<String>> MODULE_ALLOWED_GRAINS = Map.of(
            "overview", Set.of(GRAIN_PORTFOLIO),
            "holding", Set.of(GRAIN_HOLDING, GRAIN_ASSET),
            "trade", Set.of(GRAIN_TRADE, GRAIN_ASSET)
    );

    private MetricGrainPolicy() {
    }

    static String normalize(String grain) {
        return grain == null || grain.isBlank()
                ? GRAIN_PORTFOLIO : grain.trim().toUpperCase(Locale.ROOT);
    }

    static boolean isKnownModule(String moduleKey) {
        return moduleKey != null && MODULE_ALLOWED_GRAINS.containsKey(moduleKey);
    }

    static boolean isAllowedForModule(String moduleKey, String grain) {
        Set<String> allowed = MODULE_ALLOWED_GRAINS.get(moduleKey);
        if (allowed == null) {
            return true;
        }
        return allowed.contains(normalize(grain));
    }

    /** 合并物理绑定校验与粒度校验结果，返回统一刷新摘要。 */
    static MetricRefreshResultDto mergeRefreshResult(List<MetaMetricEntity> rows,
                                                     MetricRefreshResultDto columnResult) {
        List<String> invalid = new ArrayList<>();
        if (columnResult != null) {
            addDistinct(invalid, columnResult.invalidMetricCodes());
        }
        addDistinct(invalid, collectInvalidCodes(rows));
        int total = rows == null ? 0 : rows.size();
        return new MetricRefreshResultDto(total, total - invalid.size(), List.copyOf(invalid));
    }

    /** 刷新校验：粒度必须合法且与物理来源表的实体粒度一致。 */
    static List<String> collectInvalidCodes(List<MetaMetricEntity> rows) {
        List<String> invalid = new ArrayList<>();
        if (rows == null) {
            return invalid;
        }
        for (MetaMetricEntity row : rows) {
            if (row != null && !isGrainConsistent(row)) {
                invalid.add(row.getMetricCode());
            }
        }
        return invalid;
    }

    private static boolean isGrainConsistent(MetaMetricEntity metric) {
        String grain = normalize(metric.getEntityGrain());
        if (!RegisteredCkTable.isValidGrain(grain)) {
            return false;
        }
        if (metric.getSourceTable() == null || metric.getSourceTable().isBlank()) {
            return true;
        }
        Optional<RegisteredCkTable> table = RegisteredCkTable.findByTableName(metric.getSourceTable());
        return table.isEmpty() || table.get().entityGrain().equals(grain);
    }

    private static void addDistinct(List<String> target, List<String> codes) {
        if (codes == null) {
            return;
        }
        for (String code : codes) {
            if (code != null && !target.contains(code)) {
                target.add(code);
            }
        }
    }
}
