package com.risk.analytics.trade.service;

import com.risk.analytics.trade.dto.TradeAggRowDto;
import com.risk.analytics.trade.dto.TradeDailyPointDto;
import com.risk.analytics.trade.dto.TradeDistSliceDto;
import com.risk.analytics.trade.dto.TradeKpiDto;
import com.risk.analytics.trade.dto.TradeMetricRow;
import com.risk.analytics.trade.dto.TradeSummaryDimension;
import com.risk.analytics.trade.dto.TradeSummaryDto;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.common.PageResult;
import com.risk.common.QueryGuards;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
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
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 交易分析服务：组合权限前置 + 366 天护栏 + 统计内存归并 + 模板动态投影两步拼装（零 CK JOIN）。
 */
@Service
public class TradeService {

    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;
    private static final String MODULE = "trade";
    private static final String TRADE_TABLE = "dwd_trn_trade";
    private static final String ASSET_TABLE = "dwd_ast_info";

    private final TradeCkMapper tradeCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final CkMetricProjector metricProjector;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;

    public TradeService(TradeCkMapper tradeCkMapper, PortfolioAccessPolicy portfolioAccessPolicy,
                        CkMetricProjector metricProjector, MetricTemplateService metricTemplateService,
                        MetaService metaService) {
        this.tradeCkMapper = tradeCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metricProjector = metricProjector;
        this.metricTemplateService = metricTemplateService;
        this.metaService = metaService;
    }

    public TradeSummaryDto getTradeSummary(List<String> portIds, LocalDate startDate, LocalDate endDate,
                                           String dimension) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        TradeSummaryDimension dim = TradeSummaryDimension.parse(dimension);
        TradeKpiDto kpi = tradeCkMapper.sumTradeKpis(normalized, startDate, endDate);
        List<TradeDailyPointDto> dailySeries = TradeSummaryCalc.dailySeries(
                tradeCkMapper.sumTradesDaily(normalized, startDate, endDate));
        return new TradeSummaryDto(startDate, endDate, dim.name(),
                kpi == null ? 0L : kpi.getTotalCount(),
                kpi == null ? BigDecimal.ZERO : safe(kpi.getTotalAmount()),
                kpi == null ? BigDecimal.ZERO : safe(kpi.getTotalFee()),
                kpi == null ? 0L : kpi.getSecCount(),
                dailySeries, loadDistributions(normalized, startDate, endDate, dim));
    }

    public PageResult<TradeMetricRow> getTradeRecords(List<String> portIds, LocalDate startDate,
            LocalDate endDate, Long templateId, List<String> tranSides, String secKeyword,
            String counterParty, boolean includeCancelled, int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = QueryGuards.normalizePortIds(portIds);
        QueryGuards.requireDateRange(startDate, endDate, MAX_RANGE_DAYS);
        QueryGuards.requirePaging(page, size, MAX_PAGE_SIZE);
        ResolvedTemplate template = metricTemplateService.resolveTemplate(MODULE, templateId);
        List<String> matchedSecIds = resolveSecKeyword(startDate, endDate, secKeyword);
        if (matchedSecIds != null && matchedSecIds.isEmpty()) {
            return PageResult.empty(page, size);
        }
        List<MetricDefDto> tradeDefs = defsOfTable(template.metricDefs(), TRADE_TABLE);
        TradeProjectionQuery query = new TradeProjectionQuery(normalized, startDate, endDate,
                normalizeCodes(tranSides), matchedSecIds == null ? List.of() : matchedSecIds,
                counterParty, includeCancelled);
        long total = metricProjector.countTradeRows(query);
        if (total <= 0L) {
            return PageResult.of(List.of(), page, size, 0L);
        }
        List<TradeProjectedRow> projected = metricProjector.projectTradePage(query, tradeDefs, page, size);
        return assemble(template.metricDefs(), projected, page, size, total, startDate, endDate);
    }

    private List<TradeDistSliceDto> loadDistributions(List<String> portIds, LocalDate startDate,
            LocalDate endDate, TradeSummaryDimension dim) {
        if (!dim.usesAssetTable()) {
            List<TradeAggRowDto> rows = switch (dim) {
                case TRAN_SIDE -> tradeCkMapper.sumTradesByTranSide(portIds, startDate, endDate);
                case TRADE_MARKET -> tradeCkMapper.sumTradesByTradeMarket(portIds, startDate, endDate);
                default -> tradeCkMapper.sumTradesByCounterParty(portIds, startDate, endDate);
            };
            return TradeSummaryCalc.distribute(rows, Map.of());
        }
        List<TradeAggRowDto> bySecId = tradeCkMapper.sumTradesBySecId(portIds, startDate, endDate);
        if (bySecId == null || bySecId.isEmpty()) {
            return List.of();
        }
        List<String> secIds = bySecId.stream().map(TradeAggRowDto::getCategory)
                .filter(id -> id != null && !id.isBlank()).map(String::trim).distinct().toList();
        List<AssetZipperRow> zipperRows = metricProjector.projectAssetZipper(
                List.of(assetAttrDef(dim.assetMetricCode(), dim.assetColumn())), secIds, startDate, endDate);
        Map<String, String> overrides = new HashMap<>(
                TradeSummaryCalc.secCategoryIndex(zipperRows, dim.assetMetricCode()));
        for (TradeAggRowDto row : bySecId) {
            String secId = row.getCategory();
            if (secId != null && !secId.isBlank()) {
                overrides.putIfAbsent(secId.trim(), TradeSummaryCalc.UNCLASSIFIED);
            }
        }
        return TradeSummaryCalc.distribute(bySecId, overrides);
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

    private PageResult<TradeMetricRow> assemble(List<MetricDefDto> metricDefs,
            List<TradeProjectedRow> projected, int page, int size, long total,
            LocalDate startDate, LocalDate endDate) {
        if (projected == null || projected.isEmpty()) {
            return PageResult.of(List.of(), page, size, total);
        }
        List<MetricDefDto> nameDefs = List.of(
                assetAttrDef(TradeSummaryCalc.NAME_METRIC, "SEC_NAME"),
                assetAttrDef(TradeSummaryCalc.ABBR_METRIC, "SEC_ABBR"));
        Set<String> secIds = new LinkedHashSet<>();
        for (TradeProjectedRow row : projected) {
            if (row != null && row.secId() != null && !row.secId().isBlank()) {
                secIds.add(row.secId().trim());
            }
        }
        Map<String, AssetZipperRow> latest = secIds.isEmpty() ? Map.of()
                : TradeSummaryCalc.latestAssetRows(metricProjector.projectAssetZipper(
                        concat(nameDefs, defsOfTable(metricDefs, ASSET_TABLE)),
                        List.copyOf(secIds), startDate, endDate));
        Map<String, String> portNames = loadPortNames();
        List<TradeMetricRow> rows = new ArrayList<>(projected.size());
        for (TradeProjectedRow projectedRow : projected) {
            if (projectedRow == null) {
                continue;
            }
            rows.add(toMetricRow(metricDefs, projectedRow, latest, portNames));
        }
        return PageResult.of(rows, page, size, total);
    }

    private TradeMetricRow toMetricRow(List<MetricDefDto> metricDefs, TradeProjectedRow projectedRow,
            Map<String, AssetZipperRow> latest, Map<String, String> portNames) {
        String secId = projectedRow.secId() == null ? null : projectedRow.secId().trim();
        AssetZipperRow zipper = secId == null ? null : latest.get(secId);
        Map<String, MetricValueItem> tradeItems = indexItems(projectedRow.items());
        Map<String, MetricValueItem> assetItems = zipper == null ? Map.of() : indexItems(zipper.items());
        List<MetricValueItem> items = new ArrayList<>(metricDefs.size());
        for (MetricDefDto def : metricDefs) {
            MetricValueItem item = ASSET_TABLE.equals(def.sourceTable())
                    ? assetItems.get(def.metricCode()) : tradeItems.get(def.metricCode());
            items.add(item == null ? new MetricValueItem(def.metricCode(), null, null) : item);
        }
        String secName = zipper == null ? null : TradeSummaryCalc.firstNonBlank(
                TradeSummaryCalc.textValue(zipper.items(), TradeSummaryCalc.NAME_METRIC),
                TradeSummaryCalc.textValue(zipper.items(), TradeSummaryCalc.ABBR_METRIC));
        String displaySecName = secName == null || secName.isBlank() ? projectedRow.secId() : secName.trim();
        return new TradeMetricRow(projectedRow.tradeId(), projectedRow.portId(),
                portNames.get(projectedRow.portId()), projectedRow.tranDate(), projectedRow.secId(),
                displaySecName, List.copyOf(items));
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

    private Map<String, String> loadPortNames() {
        Map<String, String> map = new LinkedHashMap<>();
        List<PortfolioItemDto> portfolios = metaService.listPortfolios(null);
        if (portfolios == null) {
            return map;
        }
        for (PortfolioItemDto item : portfolios) {
            if (item != null && item.getPortId() != null) {
                map.put(item.getPortId(), item.getPortName());
            }
        }
        return map;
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

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
