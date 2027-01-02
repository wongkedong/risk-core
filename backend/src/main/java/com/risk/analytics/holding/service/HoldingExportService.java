package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.PenetrationMode;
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
import com.risk.platform.metric.projector.HoldingProjectedRow;
import com.risk.platform.metric.service.MetricTemplateService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 持仓全量资产流式导出：透传穿透模式，HOLDING 投影 + ASSET 拉链内存拼装，每批 2,000 行写 CSV。
 */
@Service
public class HoldingExportService {

    private static final String MODULE_KEY = "holding";
    private static final String GRAIN_HOLDING = "HOLDING";
    private static final String GRAIN_ASSET = "ASSET";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final String FILE_NAME = "holding_full_assets.csv";

    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final CkMetricProjector metricProjector;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;
    private final ExportValueFormatter formatter;
    private final ExportConcurrencyGuard concurrencyGuard;

    public HoldingExportService(PortfolioAccessPolicy portfolioAccessPolicy,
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
                       LocalDate endDate, String penetrationMode, Long templateId) throws IOException {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        ResolvedTemplate template = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        List<MetricDefDto> allDefs = safeDefs(template.metricDefs());
        List<MetricDefDto> holdingDefs = new ArrayList<>();
        List<MetricDefDto> assetDefs = new ArrayList<>();
        for (MetricDefDto def : allDefs) {
            if (GRAIN_ASSET.equals(def.entityGrain())) {
                assetDefs.add(def);
            } else if (GRAIN_HOLDING.equals(def.entityGrain())) {
                holdingDefs.add(def);
            } else {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "指标粒度不适用于全量资产: " + def.metricCode());
            }
        }
        ExportConcurrencyGuard.Permit permit = concurrencyGuard.acquire(requireUserId());
        try {
            long total = metricProjector.countHoldingRows(
                    normalized, mode.penetrateTypes(), startDate, endDate);
            ExportGuardException.requireWithinLimit(total);
            prepareResponse(response);
            StreamingCsvWriter writer = new StreamingCsvWriter(response.getOutputStream());
            writer.writeRow(buildHeader(allDefs));
            if (total > 0L) {
                writeBatches(writer, allDefs, holdingDefs, assetDefs,
                        normalized, mode, startDate, endDate, loadPortNames());
            }
            writer.flush();
        } finally {
            permit.close();
        }
    }

    private void writeBatches(StreamingCsvWriter writer, List<MetricDefDto> allDefs,
                              List<MetricDefDto> holdingDefs, List<MetricDefDto> assetDefs,
                              List<String> portIds, PenetrationMode mode, LocalDate startDate,
                              LocalDate endDate, Map<String, String> portNames) throws IOException {
        for (int page = 1; ; page++) {
            List<HoldingProjectedRow> rows = metricProjector.projectHoldingPage(
                    holdingDefs, portIds, mode.penetrateTypes(), startDate, endDate,
                    page, ExportGuardException.BATCH_SIZE);
            if (rows == null || rows.isEmpty()) {
                break;
            }
            List<AssetZipperRow> assetRows = loadAssetZipperRows(
                    assetDefs, rows, startDate, endDate);
            for (HoldingProjectedRow row : rows) {
                if (row == null) {
                    continue;
                }
                Map<String, MetricValueItem> valueMap = new LinkedHashMap<>();
                HoldingAllocationCalc.putItems(valueMap, row.items());
                if (!assetDefs.isEmpty()) {
                    AssetZipperRow zipper = HoldingAllocationCalc.matchZipperRow(
                            assetRows, row.secId(), row.bizDate());
                    if (zipper != null) {
                        HoldingAllocationCalc.putItems(valueMap, zipper.items());
                    }
                }
                List<MetricValueItem> ordered = HoldingAllocationCalc.orderItems(allDefs, valueMap);
                List<String> cells = new ArrayList<>(allDefs.size() + 5);
                cells.add(formatter.formatText(row.portId()));
                cells.add(formatter.formatText(portNames.get(row.portId())));
                cells.add(row.bizDate() == null
                        ? ExportValueFormatter.EMPTY : row.bizDate().toString());
                cells.add(formatter.formatText(row.secId()));
                cells.add(formatter.formatText(row.secName()));
                for (int i = 0; i < allDefs.size(); i++) {
                    MetricValueItem item = i < ordered.size() ? ordered.get(i) : null;
                    cells.add(formatter.format(item, allDefs.get(i)));
                }
                writer.writeRow(cells);
            }
            writer.flush();
        }
    }

    private List<AssetZipperRow> loadAssetZipperRows(List<MetricDefDto> assetDefs,
                                                     List<HoldingProjectedRow> rows,
                                                     LocalDate startDate, LocalDate endDate) {
        if (assetDefs.isEmpty()) {
            return List.of();
        }
        List<String> secIds = rows.stream().filter(Objects::nonNull)
                .map(HoldingProjectedRow::secId).filter(Objects::nonNull)
                .map(String::trim).filter(id -> !id.isEmpty()).distinct().toList();
        if (secIds.isEmpty()) {
            return List.of();
        }
        LocalDate minDate = rows.stream().filter(Objects::nonNull)
                .map(HoldingProjectedRow::bizDate).filter(Objects::nonNull)
                .min(LocalDate::compareTo).orElse(startDate);
        LocalDate maxDate = rows.stream().filter(Objects::nonNull)
                .map(HoldingProjectedRow::bizDate).filter(Objects::nonNull)
                .max(LocalDate::compareTo).orElse(endDate);
        List<AssetZipperRow> result = metricProjector.projectAssetZipper(
                assetDefs, secIds, minDate, maxDate);
        return result == null ? List.of() : result;
    }

    private List<String> buildHeader(List<MetricDefDto> defs) {
        List<String> header = new ArrayList<>(defs.size() + 5);
        header.add("产品代码");
        header.add("产品名称");
        header.add("统计日期");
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
