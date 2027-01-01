package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.analytics.overview.dto.OverviewTrendDto;
import com.risk.analytics.overview.dto.PortfolioMetricTrendSeries;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 产品总览多宽表协调器：锚点两步分页 + 受控并发投影 + Java 内存左连接 + 跨表趋势对齐。
 */
@Service
public class OverviewSourceCoordinator {

    private static final int MAX_CONCURRENCY = 4;
    private static final long TABLE_TIMEOUT_SECONDS = 10L;
    private static final ExecutorService PROJECTION_POOL = Executors.newFixedThreadPool(
            MAX_CONCURRENCY, runnable -> {
                Thread thread = new Thread(runnable, "overview-ck-projection");
                thread.setDaemon(true);
                return thread;
            });

    private final CkMetricProjector metricProjector;
    private final MetaService metaService;

    @Autowired
    public OverviewSourceCoordinator(CkMetricProjector metricProjector, MetaService metaService) {
        this.metricProjector = metricProjector;
        this.metaService = metaService;
    }

    public OverviewSourceCoordinator(MetaService metaService, CkMetricProjector metricProjector) {
        this(metricProjector, metaService);
    }

    public PageResult<OverviewMetricRow> getRecords(List<String> portIds, LocalDate startDate,
                                                    LocalDate endDate, ResolvedTemplate tpl,
                                                    int page, int size) {
        List<MetricDefDto> defs = tpl.metricDefs();
        Map<RegisteredCkTable, List<MetricDefDto>> defsByTable = groupDailyDefs(defs);
        if (defsByTable.isEmpty()) {
            return staticPage(portIds, defs, page, size);
        }
        RegisteredCkTable anchor = defsByTable.keySet().stream()
                .min(Comparator.comparingInt(RegisteredCkTable::priority))
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "未找到日频锚点表"));
        long total = metricProjector.countAnchor(anchor, portIds, startDate, endDate);
        if (total <= 0L) {
            return PageResult.of(List.of(), page, size, total);
        }
        List<ProjectedKey> pageKeys = metricProjector.selectAnchorKeysPage(
                anchor, portIds, startDate, endDate, page, size);
        if (pageKeys == null || pageKeys.isEmpty()) {
            return PageResult.of(List.of(), page, size, total);
        }
        List<String> pagePortIds = pageKeys.stream()
                .map(ProjectedKey::portId).filter(Objects::nonNull).distinct().toList();
        LocalDate minDate = pageKeys.stream().map(ProjectedKey::bizDate)
                .filter(Objects::nonNull).min(LocalDate::compareTo).orElse(startDate);
        LocalDate maxDate = pageKeys.stream().map(ProjectedKey::bizDate)
                .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(endDate);
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap();
        Map<ProjectedKey, Map<String, MetricValueItem>> projected =
                projectAllTables(defsByTable, pagePortIds, minDate, maxDate);
        List<OverviewMetricRow> rows = new ArrayList<>(pageKeys.size());
        for (ProjectedKey key : pageKeys) {
            PortfolioItemDto portfolio = portfolioMap.get(key.portId());
            rows.add(OverviewMetricMapper.toRow(key.portId(), key.bizDate(), defs, portfolio, projected));
        }
        return PageResult.of(rows, page, size, total);
    }

    public OverviewTrendDto getTrends(List<String> portIds, LocalDate startDate,
                                      LocalDate endDate, ResolvedTemplate tpl) {
        List<MetricDefDto> trendDefs = tpl.trendMetricDefs();
        if (trendDefs == null || trendDefs.isEmpty()) {
            return emptyTrend(portIds, startDate, endDate, tpl);
        }
        Map<RegisteredCkTable, List<MetricDefDto>> defsByTable = groupDailyDefs(trendDefs);
        if (defsByTable.isEmpty()) {
            return emptyTrend(portIds, startDate, endDate, tpl);
        }
        List<ProjectedRow> allRows = projectTrendTables(defsByTable, portIds, startDate, endDate);
        List<LocalDate> dates = OverviewMetricMapper.collectDates(allRows);
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap();
        Map<ProjectedKey, Map<String, BigDecimal>> valueIndex =
                OverviewMetricMapper.indexTrendValues(allRows);
        List<PortfolioMetricTrendSeries> series = OverviewMetricMapper.toTrendSeries(
                portIds, portfolioMap, trendDefs, dates, valueIndex);
        return new OverviewTrendDto(portIds, startDate, endDate, tpl.templateId(), dates, series);
    }

    private PageResult<OverviewMetricRow> staticPage(List<String> portIds, List<MetricDefDto> defs,
                                                     int page, int size) {
        List<String> distinctPortIds = new ArrayList<>(new LinkedHashSet<>(portIds));
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap();
        List<OverviewMetricRow> allRows = new ArrayList<>(distinctPortIds.size());
        for (String portId : distinctPortIds) {
            allRows.add(OverviewMetricMapper.toRow(portId, null, defs,
                    portfolioMap.get(portId), Map.of()));
        }
        long offset = (long) (page - 1) * size;
        int from = (int) Math.min(offset, allRows.size());
        int to = (int) Math.min(offset + size, allRows.size());
        return PageResult.of(allRows.subList(from, to), page, size, allRows.size());
    }

    private Map<ProjectedKey, Map<String, MetricValueItem>> projectAllTables(
            Map<RegisteredCkTable, List<MetricDefDto>> defsByTable,
            List<String> portIds, LocalDate minDate, LocalDate maxDate) {
        List<Map.Entry<RegisteredCkTable, List<MetricDefDto>>> entries = new ArrayList<>(defsByTable.entrySet());
        List<Callable<List<ProjectedRow>>> tasks = new ArrayList<>(entries.size());
        for (Map.Entry<RegisteredCkTable, List<MetricDefDto>> entry : entries) {
            tasks.add(() -> metricProjector.projectByDateBounds(
                    entry.getKey(), entry.getValue(), portIds, minDate, maxDate));
        }
        List<List<ProjectedRow>> results = runConcurrently(tasks);
        Map<ProjectedKey, Map<String, MetricValueItem>> merged = new LinkedHashMap<>();
        for (List<ProjectedRow> tableRows : results) {
            if (tableRows == null) {
                continue;
            }
            for (ProjectedRow row : tableRows) {
                if (row == null || row.portId() == null || row.bizDate() == null) {
                    continue;
                }
                ProjectedKey key = new ProjectedKey(row.portId(), row.bizDate());
                Map<String, MetricValueItem> itemMap = merged.computeIfAbsent(key, k -> new LinkedHashMap<>());
                if (row.items() != null) {
                    for (MetricValueItem item : row.items()) {
                        if (item != null && item.metricCode() != null) {
                            itemMap.put(item.metricCode(), item);
                        }
                    }
                }
            }
        }
        return merged;
    }

    private List<ProjectedRow> projectTrendTables(Map<RegisteredCkTable, List<MetricDefDto>> defsByTable,
                                                  List<String> portIds, LocalDate startDate, LocalDate endDate) {
        List<Map.Entry<RegisteredCkTable, List<MetricDefDto>>> entries = new ArrayList<>(defsByTable.entrySet());
        List<Callable<List<ProjectedRow>>> tasks = new ArrayList<>(entries.size());
        for (Map.Entry<RegisteredCkTable, List<MetricDefDto>> entry : entries) {
            tasks.add(() -> metricProjector.projectTrendRows(
                    entry.getKey(), entry.getValue(), portIds, startDate, endDate));
        }
        List<List<ProjectedRow>> results = runConcurrently(tasks);
        List<ProjectedRow> allRows = new ArrayList<>();
        for (List<ProjectedRow> tableRows : results) {
            if (tableRows != null) {
                allRows.addAll(tableRows);
            }
        }
        return allRows;
    }

    private <T> List<T> runConcurrently(List<Callable<T>> tasks) {
        List<Future<T>> futures = new ArrayList<>(tasks.size());
        for (Callable<T> task : tasks) {
            futures.add(PROJECTION_POOL.submit(task));
        }
        List<T> results = new ArrayList<>(futures.size());
        try {
            for (Future<T> future : futures) {
                results.add(future.get(TABLE_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        } catch (TimeoutException ex) {
            cancelAll(futures);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "ClickHouse 宽表查询超时");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            cancelAll(futures);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "ClickHouse 宽表查询被中断");
        } catch (ExecutionException ex) {
            cancelAll(futures);
            Throwable cause = ex.getCause();
            if (cause instanceof BizException bizException) {
                throw bizException;
            }
            throw new BizException(ErrorCode.INTERNAL_ERROR, "ClickHouse 宽表查询失败", cause);
        }
    }

    private void cancelAll(List<? extends Future<?>> futures) {
        for (Future<?> future : futures) {
            if (!future.isDone()) {
                future.cancel(true);
            }
        }
    }

    private Map<RegisteredCkTable, List<MetricDefDto>> groupDailyDefs(List<MetricDefDto> defs) {
        Map<RegisteredCkTable, List<MetricDefDto>> grouped = new LinkedHashMap<>();
        if (defs == null) {
            return grouped;
        }
        for (MetricDefDto def : defs) {
            if (def == null) {
                continue;
            }
            String tableName = OverviewMetricMapper.resolveSourceTable(def);
            if (tableName == null || tableName.isBlank()) {
                continue;
            }
            RegisteredCkTable table = RegisteredCkTable.findByTableName(tableName)
                    .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST,
                            "未授权的指标来源表: " + tableName));
            if (table.isStatic()) {
                continue;
            }
            grouped.computeIfAbsent(table, key -> new ArrayList<>()).add(def);
        }
        return grouped;
    }

    private Map<String, PortfolioItemDto> loadPortfolioMap() {
        Map<String, PortfolioItemDto> map = new LinkedHashMap<>();
        List<PortfolioItemDto> all = metaService.listPortfolios(null);
        if (all != null) {
            for (PortfolioItemDto item : all) {
                if (item != null && item.getPortId() != null) {
                    map.put(item.getPortId(), item);
                }
            }
        }
        return map;
    }

    private static OverviewTrendDto emptyTrend(List<String> portIds, LocalDate startDate,
                                               LocalDate endDate, ResolvedTemplate tpl) {
        return new OverviewTrendDto(portIds, startDate, endDate, tpl.templateId(), List.of(), List.of());
    }
}
