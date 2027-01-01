package com.risk.platform.metric.projector;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricRefreshResultDto;
import com.risk.platform.metric.entity.MetaMetricEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 物理列名合法性校验器：正则白名单校验 + 查询 ClickHouse system.columns 实时核验。
 * 仅通过只读 DataSource 查询元数据，不依赖任何 JdbcTemplate。
 */
@Component
public class CkColumnValidator {

    private static final Logger LOG = LoggerFactory.getLogger(CkColumnValidator.class);
    private static final Pattern SAFE_COLUMN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
    private static final Duration COLUMN_CACHE_TTL = Duration.ofMinutes(5);
    private static final long UNAVAILABLE_BACKOFF_MILLIS = 10_000L;
    private static final Set<String> VALUE_TYPES = Set.of("DECIMAL", "TEXT", "DATE");
    private static final String SYSTEM_COLUMNS_SQL =
            "SELECT name FROM system.columns WHERE database = currentDatabase() AND table = ?";

    private final DataSource ckDataSource;
    private final Cache<RegisteredCkTable, Set<String>> tableColumnsCache;
    private volatile long ckUnavailableUntil = 0L;

    public CkColumnValidator(@Qualifier("ckDs") DataSource ckDataSource) {
        this.ckDataSource = ckDataSource;
        this.tableColumnsCache = Caffeine.newBuilder()
                .maximumSize(16)
                .expireAfterWrite(COLUMN_CACHE_TTL)
                .build();
    }

    /** 列名必须为纯物理列名，严禁空白、分号、函数、表达式等任何注入字符。 */
    public void assertSafeColumn(String column) {
        if (!isSafeColumn(column)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法物理列名: " + column);
        }
    }

    public boolean isSafeColumn(String column) {
        return column != null && SAFE_COLUMN.matcher(column).matches();
    }

    /** 清空 system.columns 缓存，供热刷新重新拉取元数据。 */
    public void refresh() {
        tableColumnsCache.invalidateAll();
        ckUnavailableUntil = 0L;
    }

    /** 校验指标物理绑定是否合法，返回汇总摘要。CK 暂不可达时仅回落为正则校验。 */
    public MetricRefreshResultDto validateMetrics(List<MetaMetricEntity> metrics) {
        List<MetaMetricEntity> rows = metrics == null ? List.of() : metrics;
        List<String> invalidCodes = new ArrayList<>();
        for (MetaMetricEntity metric : rows) {
            if (!isValidBinding(metric)) {
                invalidCodes.add(metric == null ? null : metric.getMetricCode());
            }
        }
        return new MetricRefreshResultDto(rows.size(), rows.size() - invalidCodes.size(),
                List.copyOf(invalidCodes));
    }

    /** 查询并缓存表的物理列名集合；CK 不可达时返回 Optional.empty() 以触发优雅降级。 */
    public Optional<Set<String>> loadTableColumns(RegisteredCkTable table) {
        if (table == null) {
            return Optional.empty();
        }
        Set<String> cached = tableColumnsCache.getIfPresent(table);
        if (cached != null) {
            return Optional.of(cached);
        }
        if (System.currentTimeMillis() < ckUnavailableUntil) {
            return Optional.empty();
        }
        Optional<Set<String>> loaded = queryTableColumns(table);
        loaded.ifPresent(columns -> tableColumnsCache.put(table, columns));
        return loaded;
    }

    public boolean hasColumn(RegisteredCkTable table, String column) {
        if (table == null || !isSafeColumn(column)) {
            return false;
        }
        Optional<Set<String>> columns = loadTableColumns(table);
        if (columns.isEmpty()) {
            return true;
        }
        return columns.get().contains(column.toUpperCase(Locale.ROOT));
    }

    private boolean isValidBinding(MetaMetricEntity metric) {
        if (metric == null || metric.getMetricCode() == null || metric.getMetricCode().isBlank()) {
            return false;
        }
        String metricKind = isBlank(metric.getMetricKind()) ? "DIRECT_COLUMN" : metric.getMetricKind();
        if ("COMPUTED".equals(metricKind)) {
            return true;
        }
        if (!"DIRECT_COLUMN".equals(metricKind)) {
            return false;
        }
        String grain = normalizeGrain(metric.getEntityGrain());
        if (!RegisteredCkTable.isValidGrain(grain)) {
            return false;
        }
        Optional<RegisteredCkTable> table = RegisteredCkTable.findByTableName(metric.getSourceTable());
        if (table.isEmpty() || !isSafeColumn(metric.getSourceColumn())) {
            return false;
        }
        if (!table.get().entityGrain().equals(grain)) {
            return false;
        }
        String valueType = isBlank(metric.getValueType()) ? "DECIMAL" : metric.getValueType();
        if (!VALUE_TYPES.contains(valueType)) {
            return false;
        }
        if (table.get().isStatic()) {
            return true;
        }
        return hasColumn(table.get(), metric.getSourceColumn());
    }

    private Optional<Set<String>> queryTableColumns(RegisteredCkTable table) {
        try (Connection connection = ckDataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SYSTEM_COLUMNS_SQL)) {
            statement.setQueryTimeout(3);
            statement.setString(1, table.tableName());
            Set<String> columns = new HashSet<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString(1);
                    if (name != null) {
                        columns.add(name.toUpperCase(Locale.ROOT));
                    }
                }
            }
            return Optional.of(Set.copyOf(columns));
        } catch (Exception ex) {
            ckUnavailableUntil = System.currentTimeMillis() + UNAVAILABLE_BACKOFF_MILLIS;
            LOG.warn("查询 ClickHouse system.columns 失败，降级为正则校验: table={}, reason={}",
                    table.tableName(), ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String normalizeGrain(String grain) {
        return isBlank(grain) ? "PORTFOLIO" : grain.trim().toUpperCase(Locale.ROOT);
    }
}
