package com.risk.analytics.overview.service;

import com.risk.analytics.overview.dto.OverviewMetricRow;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.QueryGuards;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.export.ExportConcurrencyGuard;
import com.risk.platform.export.ExportGuardException;
import com.risk.platform.export.ExportValueFormatter;
import com.risk.platform.export.StreamingCsvWriter;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import com.risk.platform.metric.service.MetricTemplateService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 产品总览全量流式导出：50,000 行上限、每批 2,000 行分页投影并即时 flush，零全量驻留。
 */
@Service
public class OverviewExportService {

    private static final String MODULE_KEY = "overview";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final String FILE_NAME = "overview_export.csv";

    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final CkMetricProjector metricProjector;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;
    private final ExportValueFormatter formatter;
    private final ExportConcurrencyGuard concurrencyGuard;

    public OverviewExportService(PortfolioAccessPolicy portfolioAccessPolicy,
                                 CkMetricProjector metricProjector,
                                 MetricTemplateService metricTemplateService,
                                 MetaService metaService,
                                 ExportValueFormatter formatter,
                                 ExportConcurrencyGuard concurrencyGuard) {
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metricProjector = metricProjector;
        this.metricTemplateService = metricTemplateService;
        this.metaService = metaService;
        this.formatter = formatter;
        this.concurrencyGuard = concurrencyGuard;
    }

    public void export(HttpServletResponse response, List<String> portIds, LocalDate startDate,
                       LocalDate endDate, Long templateId) throws IOException {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        ResolvedTemplate template = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        List<MetricDefDto> defs = safeDefs(template.metricDefs());
        ExportConcurrencyGuard.Permit permit = concurrencyGuard.acquire(requireUserId());
        try {
            Map<RegisteredCkTable, List<MetricDefDto>> defsByTable = groupDailyDefs(defs);
            RegisteredCkTable anchor = defsByTable.isEmpty() ? null : defsByTable.keySet().stream()
                    .min(Comparator.comparingInt(RegisteredCkTable::priority)).orElse(null);
            long total = anchor == null ? normalized.size()
                    : metricProjector.countAnchor(anchor, normalized, startDate, endDate);
            ExportGuardException.requireWithinLimit(total);
            prepareResponse(response);
            StreamingCsvWriter writer = new StreamingCsvWriter(response.getOutputStream());
            writer.writeRow(buildHeader(defs));
            if (anchor == null) {
                writeStaticRows(writer, normalized, defs, loadPortfolioMap());
            } else if (total > 0L) {
                writeDailyRows(writer, defs, defsByTable, anchor, normalized, startDate, endDate);
            }
            writer.flush();
        } finally {
            permit.close();
        }
    }

    private void writeStaticRows(StreamingCsvWriter writer, List<String> portIds,
                                 List<MetricDefDto> defs,
                                 Map<String, PortfolioItemDto> portfolioMap) throws IOException {
        for (String portId : portIds) {
            OverviewMetricRow row = OverviewMetricMapper.toRow(
                    portId, null, defs, portfolioMap.get(portId), Map.of());
            writeDataRow(writer, defs, row);
        }
    }

    private void writeDailyRows(StreamingCsvWriter writer, List<MetricDefDto> defs,
                                Map<RegisteredCkTable, List<MetricDefDto>> defsByTable,
                                RegisteredCkTable anchor, List<String> portIds,
                                LocalDate startDate, LocalDate endDate) throws IOException {
        Map<String, PortfolioItemDto> portfolioMap = loadPortfolioMap();
        for (int page = 1; ; page++) {
            List<ProjectedKey> keys = metricProjector.selectAnchorKeysPage(
                    anchor, portIds, startDate, endDate, page, ExportGuardException.BATCH_SIZE);
            if (keys == null || keys.isEmpty()) {
                break;
            }
            List<String> pagePortIds = keys.stream().map(ProjectedKey::portId)
                    .filter(Objects::nonNull).distinct().toList();
            LocalDate minDate = keys.stream().map(ProjectedKey::bizDate)
                    .filter(Objects::nonNull).min(LocalDate::compareTo).orElse(startDate);
            LocalDate maxDate = keys.stream().map(ProjectedKey::bizDate)
                    .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(endDate);
            Map<ProjectedKey, Map<String, MetricValueItem>> projected =
                    projectTables(defsByTable, pagePortIds, minDate, maxDate);
            for (ProjectedKey key : keys) {
                OverviewMetricRow row = OverviewMetricMapper.toRow(
                        key.portId(), key.bizDate(), defs, portfolioMap.get(key.portId()), projected);
                writeDataRow(writer, defs, row);
            }
            writer.flush();
        }
    }

    private Map<ProjectedKey, Map<String, MetricValueItem>> projectTables(
            Map<RegisteredCkTable, List<MetricDefDto>> defsByTable,
            List<String> portIds, LocalDate minDate, LocalDate maxDate) {
        Map<ProjectedKey, Map<String, MetricValueItem>> merged = new LinkedHashMap<>();
        for (Map.Entry<RegisteredCkTable, List<MetricDefDto>> entry : defsByTable.entrySet()) {
            List<ProjectedRow> rows = metricProjector.projectByDateBounds(
                    entry.getKey(), entry.getValue(), portIds, minDate, maxDate);
            if (rows == null) {
                continue;
            }
            for (ProjectedRow row : rows) {
                if (row == null || row.portId() == null || row.bizDate() == null) {
                    continue;
                }
                Map<String, MetricValueItem> items = merged.computeIfAbsent(
                        new ProjectedKey(row.portId(), row.bizDate()), k -> new LinkedHashMap<>());
                if (row.items() != null) {
                    for (MetricValueItem item : row.items()) {
                        if (item != null && item.metricCode() != null) {
                            items.put(item.metricCode(), item);
                        }
                    }
                }
            }
        }
        return merged;
    }

    private void writeDataRow(StreamingCsvWriter writer, List<MetricDefDto> defs,
                              OverviewMetricRow row) throws IOException {
        List<String> cells = new ArrayList<>(defs.size() + 3);
        cells.add(formatter.formatText(row.portId()));
        cells.add(formatter.formatText(row.portName()));
        cells.add(row.bizDate() == null ? ExportValueFormatter.EMPTY : row.bizDate().toString());
        for (int i = 0; i < defs.size(); i++) {
            MetricValueItem item = row.items() != null && i < row.items().size()
                    ? row.items().get(i) : null;
            cells.add(formatter.format(item, defs.get(i)));
        }
        writer.writeRow(cells);
    }

    private List<String> buildHeader(List<MetricDefDto> defs) {
        List<String> header = new ArrayList<>(defs.size() + 3);
        header.add("产品代码");
        header.add("产品名称");
        header.add("统计日期");
        for (MetricDefDto def : defs) {
            header.add(formatter.formatText(def.metricName()));
        }
        return header;
    }

    private Map<RegisteredCkTable, List<MetricDefDto>> groupDailyDefs(List<MetricDefDto> defs) {
        Map<RegisteredCkTable, List<MetricDefDto>> grouped = new LinkedHashMap<>();
        for (MetricDefDto def : defs) {
            String tableName = OverviewMetricMapper.resolveSourceTable(def);
            if (tableName == null || tableName.isBlank()) {
                continue;
            }
            RegisteredCkTable table = RegisteredCkTable.findByTableName(tableName)
                    .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST,
                            "未授权的指标来源表: " + tableName));
            if (!table.isStatic()) {
                grouped.computeIfAbsent(table, key -> new ArrayList<>()).add(def);
            }
        }
        return grouped;
    }

    private Map<String, PortfolioItemDto> loadPortfolioMap() {
        Map<String, PortfolioItemDto> map = new LinkedHashMap<>();
        List<PortfolioItemDto> portfolios = metaService.listPortfolios(null);
        if (portfolios != null) {
            for (PortfolioItemDto item : portfolios) {
                if (item != null && item.getPortId() != null) {
                    map.put(item.getPortId(), item);
                }
            }
        }
        return map;
    }

    private static List<MetricDefDto> safeDefs(List<MetricDefDto> defs) {
        return defs == null ? List.of() : defs.stream().filter(Objects::nonNull).toList();
    }

    private static Long requireUserId() {
        UserPrincipal user = RequestContext.get();
        if (user == null || user.id() == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return user.id();
    }

    private static void prepareResponse(HttpServletResponse response) throws IOException {
        String encoded = URLEncoder.encode(FILE_NAME, StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encoded);
    }
}
