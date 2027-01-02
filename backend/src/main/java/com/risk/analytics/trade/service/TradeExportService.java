package com.risk.analytics.trade.service;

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
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.TradeProjectedRow;
import com.risk.platform.metric.projector.TradeProjectionQuery;
import com.risk.platform.metric.service.MetricTemplateService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 交易资产明细流式导出：透传筛选条件与 includeCancelled，交易投影 + 证券名称内存拼装后分批写 CSV。
 */
@Service
public class TradeExportService {

    private static final String MODULE = "trade";
    private static final String TRADE_TABLE = "dwd_trn_trade";
    private static final String ASSET_TABLE = "dwd_ast_info";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final String FILE_NAME = "trade_asset_records.csv";

    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final CkMetricProjector metricProjector;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;
    private final ExportValueFormatter formatter;
    private final ExportConcurrencyGuard concurrencyGuard;

    public TradeExportService(PortfolioAccessPolicy portfolioAccessPolicy,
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
                       LocalDate endDate, Long templateId, List<String> tranSides,
                       String secKeyword, String counterParty, boolean includeCancelled)
            throws IOException {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        ResolvedTemplate template = metricTemplateService.resolveTemplate(MODULE, templateId);
        List<MetricDefDto> defs = safeDefs(template.metricDefs());
        List<String> matchedSecIds = resolveSecKeyword(startDate, endDate, secKeyword);
        TradeProjectionQuery query = new TradeProjectionQuery(normalized, startDate, endDate,
                normalizeCodes(tranSides), matchedSecIds == null ? List.of() : matchedSecIds,
                counterParty, includeCancelled);
        ExportConcurrencyGuard.Permit permit = concurrencyGuard.acquire(requireUserId());
        try {
            long total = metricProjector.countTradeRows(query);
            ExportGuardException.requireWithinLimit(total);
            prepareResponse(response);
            StreamingCsvWriter writer = new StreamingCsvWriter(response.getOutputStream());
            writer.writeRow(buildHeader(defs));
            if (total > 0L) {
                writeBatches(writer, defs, query, startDate, endDate);
            }
            writer.flush();
        } finally {
            permit.close();
        }
    }

    private void writeBatches(StreamingCsvWriter writer, List<MetricDefDto> metricDefs,
                              TradeProjectionQuery query, LocalDate startDate, LocalDate endDate)
            throws IOException {
        List<MetricDefDto> tradeDefs = defsOfTable(metricDefs, TRADE_TABLE);
        Map<String, String> portNames = loadPortNames();
        List<MetricDefDto> assetDefs = concat(List.of(
                assetAttrDef(TradeSummaryCalc.NAME_METRIC, "SEC_NAME"),
                assetAttrDef(TradeSummaryCalc.ABBR_METRIC, "SEC_ABBR")),
                defsOfTable(metricDefs, ASSET_TABLE));
        for (int page = 1; ; page++) {
            List<TradeProjectedRow> rows = metricProjector.projectTradePage(
                    query, tradeDefs, page, ExportGuardException.BATCH_SIZE);
            if (rows == null || rows.isEmpty()) {
                break;
            }
            Map<String, AssetZipperRow> latest = loadAssetRows(assetDefs, rows, startDate, endDate);
            for (TradeProjectedRow row : rows) {
                if (row == null) {
                    continue;
                }
                writeRow(writer, metricDefs, row, latest, portNames);
            }
            writer.flush();
        }
    }

    private void writeRow(StreamingCsvWriter writer, List<MetricDefDto> metricDefs,
                          TradeProjectedRow row, Map<String, AssetZipperRow> latest,
                          Map<String, String> portNames) throws IOException {
        String secId = row.secId() == null ? null : row.secId().trim();
        AssetZipperRow zipper = secId == null ? null : latest.get(secId);
        Map<String, MetricValueItem> tradeItems = indexItems(row.items());
        Map<String, MetricValueItem> assetItems = zipper == null ? Map.of() : indexItems(zipper.items());
        String secName = zipper == null ? null : TradeSummaryCalc.firstNonBlank(
                TradeSummaryCalc.textValue(zipper.items(), TradeSummaryCalc.NAME_METRIC),
                TradeSummaryCalc.textValue(zipper.items(), TradeSummaryCalc.ABBR_METRIC));
        String displayName = secName == null || secName.isBlank() ? row.secId() : secName.trim();
        List<String> cells = new ArrayList<>(metricDefs.size() + 5);
        cells.add(formatter.formatText(row.portId()));
        cells.add(formatter.formatText(portNames.get(row.portId())));
        cells.add(row.tranDate() == null ? ExportValueFormatter.EMPTY : row.tranDate().toString());
        cells.add(formatter.formatText(row.secId()));
        cells.add(formatter.formatText(displayName));
        for (MetricDefDto def : metricDefs) {
            MetricValueItem item = ASSET_TABLE.equals(def.sourceTable())
                    ? assetItems.get(def.metricCode()) : tradeItems.get(def.metricCode());
            cells.add(formatter.format(item, def));
        }
        writer.writeRow(cells);
    }

    private Map<String, AssetZipperRow> loadAssetRows(List<MetricDefDto> assetDefs,
                                                      List<TradeProjectedRow> rows,
                                                      LocalDate startDate, LocalDate endDate) {
        Set<String> secIds = new LinkedHashSet<>();
        for (TradeProjectedRow row : rows) {
            if (row != null && row.secId() != null && !row.secId().isBlank()) {
                secIds.add(row.secId().trim());
            }
        }
        if (secIds.isEmpty()) {
            return Map.of();
        }
        return TradeSummaryCalc.latestAssetRows(metricProjector.projectAssetZipper(
                assetDefs, List.copyOf(secIds), startDate, endDate));
    }

    private List<String> resolveSecKeyword(LocalDate startDate, LocalDate endDate, String secKeyword) {
        if (secKeyword == null || secKeyword.isBlank()) {
            return null;
        }
        String keyword = secKeyword.trim();
        Set<String> candidates = new LinkedHashSet<>();
        List<String> matched = metricProjector.findSecIdsByKeyword(keyword, startDate, endDate);
        if (matched != null) {
            matched.stream().filter(id -> id != null && !id.isBlank())
                    .map(String::trim).forEach(candidates::add);
        }
        candidates.add(keyword);
        return List.copyOf(candidates);
    }

    private List<String> buildHeader(List<MetricDefDto> defs) {
        List<String> header = new ArrayList<>(defs.size() + 5);
        header.add("产品代码");
        header.add("产品名称");
        header.add("交易日期");
        header.add("证券代码");
        header.add("证券名称");
        for (MetricDefDto def : defs) {
            header.add(formatter.formatText(def.metricName()));
        }
        return header;
    }

    private Map<String, String> loadPortNames() {
        Map<String, String> map = new LinkedHashMap<>();
        List<PortfolioItemDto> portfolios = metaService.listPortfolios(null);
        if (portfolios != null) {
            for (PortfolioItemDto item : portfolios) {
                if (item != null && item.getPortId() != null) {
                    map.put(item.getPortId(), item.getPortName());
                }
            }
        }
        return map;
    }

    private static MetricDefDto assetAttrDef(String code, String column) {
        return new MetricDefDto(code, column, "ASSET_ATTR", "证券与分类属性", "ASSET_ATTR", "TEXT",
                2, "", 0, "", 0, "DIRECT_COLUMN", ASSET_TABLE, column, "TEXT", "ASSET");
    }

    private static List<MetricDefDto> defsOfTable(List<MetricDefDto> defs, String tableName) {
        return defs == null ? List.of() : defs.stream()
                .filter(def -> def != null && tableName.equals(def.sourceTable())).toList();
    }

    private static List<MetricDefDto> concat(List<MetricDefDto> first, List<MetricDefDto> second) {
        List<MetricDefDto> all = new ArrayList<>(first.size() + second.size());
        all.addAll(first);
        all.addAll(second);
        return List.copyOf(all);
    }

    private static Map<String, MetricValueItem> indexItems(List<MetricValueItem> items) {
        Map<String, MetricValueItem> index = new LinkedHashMap<>();
        if (items != null) {
            for (MetricValueItem item : items) {
                if (item != null && item.metricCode() != null) {
                    index.putIfAbsent(item.metricCode(), item);
                }
            }
        }
        return index;
    }

    private static List<MetricDefDto> safeDefs(List<MetricDefDto> defs) {
        return defs == null ? List.of() : defs.stream().filter(Objects::nonNull).toList();
    }

    private static List<String> normalizeCodes(List<String> codes) {
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        if (codes != null) {
            for (String code : codes) {
                if (code != null && !code.isBlank()) {
                    distinct.add(code.trim());
                }
            }
        }
        return List.copyOf(distinct);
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
