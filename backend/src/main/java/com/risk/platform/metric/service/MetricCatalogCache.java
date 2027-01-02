package com.risk.platform.metric.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.mapper.mysql.MetricMetadataMapper;

import java.time.Duration;
import java.util.List;

/**
 * 指标目录短 TTL Caffeine 缓存：默认 5 分钟过期，支持热刷新清空。
 */
final class MetricCatalogCache {

    private static final Duration CATALOG_CACHE_TTL = Duration.ofMinutes(5);

    private final MetricMetadataMapper metadataMapper;
    private final Cache<String, List<MetricDefDto>> catalogCache;

    MetricCatalogCache(MetricMetadataMapper metadataMapper) {
        this.metadataMapper = metadataMapper;
        this.catalogCache = Caffeine.newBuilder()
                .maximumSize(16)
                .expireAfterWrite(CATALOG_CACHE_TTL)
                .build();
    }

    List<MetricDefDto> getCatalog(String moduleKey) {
        List<MetricDefDto> cached = catalogCache.get(moduleKey, this::loadCatalog);
        return cached == null ? List.of() : cached;
    }

    List<MetaMetricEntity> findAllEnabled() {
        List<MetaMetricEntity> rows = metadataMapper.findAllEnabled();
        return rows == null ? List.of() : rows;
    }

    void invalidateAll() {
        catalogCache.invalidateAll();
    }

    private List<MetricDefDto> loadCatalog(String moduleKey) {
        List<MetaMetricEntity> rows = metadataMapper.findEnabledByModule(moduleKey);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return List.copyOf(rows.stream().map(this::toDef).toList());
    }

    private MetricDefDto toDef(MetaMetricEntity e) {
        return new MetricDefDto(e.getMetricCode(), e.getMetricName(), e.getCategoryCode(), e.getCategoryName(),
                e.getSourceGroup(), e.getFormatType(), e.getDecimalPlaces(), e.getUnit(), e.getTrendCapable(),
                e.getDescription(), e.getSortOrder(), e.getMetricKind(), e.getSourceTable(),
                e.getSourceColumn(), e.getValueType(), e.getEntityGrain(), e.getDictType());
    }
}
