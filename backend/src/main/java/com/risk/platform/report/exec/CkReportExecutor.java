package com.risk.platform.report.exec;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.QueryGuards;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.ck.CkSlowQueryLogger;
import com.risk.platform.export.ExportConcurrencyGuard;
import com.risk.platform.export.ExportGuardException;
import com.risk.platform.export.StreamingCsvWriter;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.exec.ReportPublishedCache.PublishedReport;
import com.risk.platform.report.exec.TabularDtos.ReportQueryRequest;
import com.risk.platform.report.exec.TabularDtos.TabularPageResponse;
import com.risk.platform.report.linter.CkSqlLinter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 唯一受控台账执行器：只读已发布快照，强制组合权限/20 组合/366 天/分页与流式导出护栏。
 */
@Component
public class CkReportExecutor {

    private static final long MAX_RANGE_DAYS = 366L;
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 200;
    private static final int EXPORT_BATCH_SIZE = ExportGuardException.BATCH_SIZE;

    private final NamedParameterJdbcTemplate ckJdbcTemplate;
    private final ReportPublishedCache reportPublishedCache;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final ReportEnrichmentHelper enrichmentHelper;
    private final ExportConcurrencyGuard exportConcurrencyGuard;
    private final ReportTableFormatter tableFormatter;

    public CkReportExecutor(@Qualifier("ckNamedParameterJdbcTemplate") NamedParameterJdbcTemplate ckJdbcTemplate,
                            ReportPublishedCache reportPublishedCache,
                            PortfolioAccessPolicy portfolioAccessPolicy,
                            ReportEnrichmentHelper enrichmentHelper,
                            ExportConcurrencyGuard exportConcurrencyGuard,
                            ReportTableFormatter tableFormatter) {
        this.ckJdbcTemplate = ckJdbcTemplate;
        this.reportPublishedCache = reportPublishedCache;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.enrichmentHelper = enrichmentHelper;
        this.exportConcurrencyGuard = exportConcurrencyGuard;
        this.tableFormatter = tableFormatter;
    }

    public TabularPageResponse query(String reportCode, ReportQueryRequest request) {
        PublishedReport report = requirePublished(reportCode);
        QueryContext context = buildContext(report, request);
        int page = normalizePage(request == null ? null : request.page());
        int size = normalizeSize(request == null ? null : request.size());
        long total = countRows(context);
        RawTable raw = loadRawPage(context, page, size);
        List<ReportColumnDef> outputColumns = tableFormatter.resolveColumns(
                report, raw.columnKeys(), raw.rows());
        List<List<String>> rows = tableFormatter.formatRows(
                raw.rows(), outputColumns, null, false);
        return new TabularPageResponse(tableFormatter.toMetas(outputColumns), rows, page, size, total);
    }

    public void export(String reportCode, ReportQueryRequest request,
                       HttpServletResponse response) throws IOException {
        PublishedReport report = requirePublished(reportCode);
        QueryContext context = buildContext(report, request);
        ExportConcurrencyGuard.Permit permit = exportConcurrencyGuard.acquire(requireUserId());
        try {
            long total = countRows(context);
            ExportGuardException.requireWithinLimit(total);
            prepareResponse(response, reportCode);
            StreamingCsvWriter writer = new StreamingCsvWriter(response.getOutputStream());
            Map<String, Map<String, String>> dictIndex = tableFormatter.loadDictIndex();
            RawTable batch = loadRawPage(context, 1, EXPORT_BATCH_SIZE);
            List<ReportColumnDef> outputColumns = tableFormatter.resolveColumns(
                    report, batch.columnKeys(), batch.rows());
            List<ReportColumnDef> visibleColumns = outputColumns.stream()
                    .filter(column -> column.visible() == null || column.visible())
                    .toList();
            writer.writeRow(tableFormatter.headerTitles(visibleColumns));
            long processed = tableFormatter.writeBatch(
                    writer, batch.rows(), visibleColumns, dictIndex);
            int page = 1;
            while (!batch.rows().isEmpty() && processed < total) {
                page++;
                batch = loadRawPage(context, page, EXPORT_BATCH_SIZE);
                if (batch.rows().isEmpty()) {
                    break;
                }
                ExportGuardException.requireWithinLimit(processed + batch.rows().size());
                processed += tableFormatter.writeBatch(
                        writer, batch.rows(), visibleColumns, dictIndex);
            }
            writer.flush();
        } finally {
            permit.close();
        }
    }

    private PublishedReport requirePublished(String reportCode) {
        PublishedReport report = reportPublishedCache.findPublished(reportCode);
        if (report == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "台账未发布或已下线: " + reportCode);
        }
        CkSqlLinter.assertValid(report.sqlTemplate(), report.dateMode());
        return report;
    }

    private QueryContext buildContext(PublishedReport report, ReportQueryRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "查询条件不能为空");
        }
        portfolioAccessPolicy.assertCanAccessAll(request.portIds());
        List<String> portIds = QueryGuards.normalizePortIds(request.portIds());
        LocalDate startDate = request.startDate();
        LocalDate endDate = request.endDate();
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        MapSqlParameterSource params = new MapSqlParameterSource();
        params.addValue("portIds", portIds);
        LocalDate asOfDate = endDate;
        if (report.dateMode() == ReportDateMode.AS_OF_DATE) {
            params.addValue("asOfDate", asOfDate);
        } else {
            params.addValue("startDate", startDate);
            params.addValue("endDate", endDate);
        }
        ReportSqlSupport.bindFilters(report.filters(), request.filters(), params);
        String baseSql = ReportSqlSupport.stripTrailingLimit(report.sqlTemplate());
        return new QueryContext(report, startDate, endDate, asOfDate, baseSql, params);
    }

    private long countRows(QueryContext context) {
        String sql = ReportSqlSupport.buildCountSql(context.baseSql());
        Long total = CkSlowQueryLogger.timed("CkReportExecutor.countRows",
                () -> ckJdbcTemplate.queryForObject(sql, context.params(), Long.class));
        return total == null ? 0L : total;
    }

    private RawTable loadRawPage(QueryContext context, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource(context.params().getValues());
        params.addValue("__limit", size);
        params.addValue("__offset", (long) (page - 1) * size);
        String sql = ReportSqlSupport.buildPageSql(context.baseSql());
        RawTable raw = CkSlowQueryLogger.timed("CkReportExecutor.queryPage",
                () -> ckJdbcTemplate.query(sql, params,
                        (ResultSetExtractor<RawTable>) CkReportExecutor::readTable));
        if (raw == null) {
            raw = new RawTable(List.of(), new ArrayList<>());
        }
        enrichmentHelper.enrich(raw.rows(), context.report().enrichmentTypes(),
                context.startDate(), context.endDate(), context.asOfDate());
        return raw;
    }

    private static RawTable readTable(ResultSet resultSet) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        int count = metaData.getColumnCount();
        List<String> keys = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            String label = metaData.getColumnLabel(i);
            if (label == null || label.isBlank()) {
                label = metaData.getColumnName(i);
            }
            keys.add(label == null ? "COL_" + i : label.trim().toUpperCase(Locale.ROOT));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        while (resultSet.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= count; i++) {
                row.put(keys.get(i - 1), resultSet.getObject(i));
            }
            rows.add(row);
        }
        return new RawTable(List.copyOf(keys), rows);
    }

    private int normalizePage(Integer page) {
        int value = page == null ? 1 : page;
        if (value < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        return value;
    }

    private int normalizeSize(Integer size) {
        int value = size == null ? DEFAULT_PAGE_SIZE : size;
        if (value < 1 || value > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "size 必须在 1~" + MAX_PAGE_SIZE + " 之间");
        }
        return value;
    }

    private Long requireUserId() {
        UserPrincipal user = RequestContext.get();
        if (user == null || user.id() == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return user.id();
    }

    private void prepareResponse(HttpServletResponse response, String reportCode) throws IOException {
        String fileName = (reportCode == null ? "report" : reportCode) + ".csv";
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encoded);
    }

    private record QueryContext(
            PublishedReport report,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate asOfDate,
            String baseSql,
            MapSqlParameterSource params
    ) {
    }

    private record RawTable(List<String> columnKeys, List<Map<String, Object>> rows) {
    }
}
