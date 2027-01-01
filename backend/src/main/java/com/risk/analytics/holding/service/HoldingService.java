package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.FullAssetMetricRow;
import com.risk.analytics.holding.dto.HoldingAllocationDto;
import com.risk.analytics.holding.dto.HoldingDetailRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.HoldingSeriesDailyRow;
import com.risk.analytics.holding.dto.HoldingSeriesDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.HoldingProjectedRow;
import com.risk.platform.metric.service.MetricTemplateService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 持仓分析服务：组合权限守卫 + 参数防守 + 卡片 a 资产配置（联动明细）与卡片 b 全量资产编排。
 */
@Service
public class HoldingService {

    private static final String MODULE_KEY = "holding";
    private static final String GRAIN_HOLDING = "HOLDING";
    private static final String GRAIN_ASSET = "ASSET";
    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;

    private final HoldingCkMapper holdingCkMapper;
    private final CkMetricProjector metricProjector;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final MetricTemplateService metricTemplateService;
    private final MetaService metaService;

    public HoldingService(HoldingCkMapper holdingCkMapper, CkMetricProjector metricProjector,
            PortfolioAccessPolicy portfolioAccessPolicy,
            MetricTemplateService metricTemplateService, MetaService metaService) {
        this.holdingCkMapper = holdingCkMapper;
        this.metricProjector = metricProjector;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metricTemplateService = metricTemplateService;
        this.metaService = metaService;
    }

    public HoldingAllocationDto getAllocation(List<String> portIds, LocalDate bizDate,
            String penetrationMode, String dimension) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        requireBizDate(bizDate);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        AllocationDimension dim = AllocationDimension.parse(dimension);
        List<HoldingItemDto> rows = loadHoldings(normalized, bizDate, mode);
        Map<String, String> assetCategories = dim.usesAssetTable()
                ? loadAssetCategories(rows, bizDate, dim) : Map.of();
        return HoldingAllocationCalc.aggregate(rows, bizDate, mode, dim, assetCategories);
    }

    public PageResult<HoldingDetailRowDto> getAllocationDetails(List<String> portIds, LocalDate bizDate,
            String penetrationMode, String dimension, String category, int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        requireBizDate(bizDate);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        AllocationDimension dim = AllocationDimension.parse(dimension);
        validatePaging(page, size);
        List<HoldingItemDto> rows = loadHoldings(normalized, bizDate, mode);
        Map<String, String> assetCategories = dim.usesAssetTable()
                ? loadAssetCategories(rows, bizDate, dim) : Map.of();
        BigDecimal totalFullMv = HoldingAllocationCalc.totalFullMv(rows);
        String categoryFilter = normalizeCategoryFilter(category);
        List<HoldingItemDto> filtered = new ArrayList<>();
        for (HoldingItemDto row : rows) {
            if (row == null) {
                continue;
            }
            String rowCategory = HoldingAllocationCalc.categoryOf(row, dim, assetCategories);
            if (categoryFilter == null || categoryFilter.equals(rowCategory)) {
                filtered.add(row);
            }
        }
        long totalCount = filtered.size();
        if (totalCount == 0L) {
            return PageResult.of(List.of(), page, size, 0L);
        }
        Map<String, BigDecimal> netAssets = loadNetAssets(normalized, bizDate);
        Map<String, String> portNames = loadPortNames();
        long offset = (long) (page - 1) * size;
        int from = (int) Math.min(offset, totalCount);
        int to = (int) Math.min(offset + size, totalCount);
        List<HoldingDetailRowDto> items = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) {
            HoldingItemDto row = filtered.get(i);
            String rowCategory = HoldingAllocationCalc.categoryOf(row, dim, assetCategories);
            BigDecimal netAsset = row.getPortId() == null ? null : netAssets.get(row.getPortId());
            items.add(HoldingAllocationCalc.toDetailRow(row, portNames.get(row.getPortId()),
                    rowCategory, totalFullMv, netAsset));
        }
        return PageResult.of(items, page, size, totalCount);
    }

    public PageResult<FullAssetMetricRow> getFullAssets(List<String> portIds, LocalDate startDate,
            LocalDate endDate, String penetrationMode, Long templateId, int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        validatePaging(page, size);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        ResolvedTemplate tpl = metricTemplateService.resolveTemplate(MODULE_KEY, templateId);
        List<MetricDefDto> allDefs = tpl.metricDefs() == null ? List.of() : tpl.metricDefs();
        List<MetricDefDto> holdingDefs = new ArrayList<>();
        List<MetricDefDto> assetDefs = new ArrayList<>();
        for (MetricDefDto def : allDefs) {
            if (def == null) {
                continue;
            }
            if (GRAIN_ASSET.equals(def.entityGrain())) {
                assetDefs.add(def);
            } else if (GRAIN_HOLDING.equals(def.entityGrain())) {
                holdingDefs.add(def);
            } else {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "指标粒度不适用于全量资产: " + def.metricCode());
            }
        }
        long total = metricProjector.countHoldingRows(normalized, mode.penetrateTypes(), startDate, endDate);
        if (total <= 0L) {
            return PageResult.of(List.of(), page, size, total);
        }
        List<HoldingProjectedRow> pageRows = metricProjector.projectHoldingPage(
                holdingDefs, normalized, mode.penetrateTypes(), startDate, endDate, page, size);
        if (pageRows == null || pageRows.isEmpty()) {
            return PageResult.of(List.of(), page, size, total);
        }
        List<AssetZipperRow> assetRows = loadAssetZipperRows(assetDefs, pageRows, startDate, endDate);
        Map<String, String> portNames = loadPortNames();
        List<FullAssetMetricRow> items = new ArrayList<>(pageRows.size());
        for (HoldingProjectedRow row : pageRows) {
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
            items.add(new FullAssetMetricRow(row.portId(), portNames.get(row.portId()),
                    row.bizDate(), row.secId(), row.secName(), ordered));
        }
        return PageResult.of(items, page, size, total);
    }

    public HoldingSeriesDto getHoldingSeries(List<String> portIds, LocalDate startDate, LocalDate endDate, String penetrationMode, String dimension) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        AllocationDimension dim = AllocationDimension.parse(dimension);
        List<HoldingSeriesDailyRow> rows = holdingCkMapper.selectDailyMvForSeries(
                normalized, startDate, endDate, mode.penetrateTypes());
        List<AssetZipperRow> zipperRows = List.of();
        if (dim.usesAssetTable() && rows != null && !rows.isEmpty()) {
            List<String> secIds = HoldingSeriesCalc.distinctSecIds(rows);
            if (!secIds.isEmpty()) {
                zipperRows = metricProjector.projectAssetZipper(
                        List.of(HoldingSeriesCalc.assetMetricDef(dim)), secIds, startDate, endDate);
            }
        }
        return HoldingSeriesCalc.aggregate(rows, startDate, endDate, mode, dim, zipperRows);
    }

    private List<HoldingItemDto> loadHoldings(List<String> portIds, LocalDate bizDate, PenetrationMode mode) {
        List<HoldingItemDto> rows = holdingCkMapper.findHoldings(portIds, bizDate, mode.penetrateTypes());
        return rows == null ? List.of() : rows;
    }

    private Map<String, String> loadAssetCategories(List<HoldingItemDto> rows, LocalDate bizDate,
                                                    AllocationDimension dim) {
        List<String> secIds = rows.stream().filter(Objects::nonNull)
                .map(HoldingItemDto::getSecId).filter(Objects::nonNull)
                .map(String::trim).filter(id -> !id.isEmpty()).distinct().toList();
        if (secIds.isEmpty()) {
            return Map.of();
        }
        MetricDefDto def = HoldingSeriesCalc.assetMetricDef(dim);
        List<AssetZipperRow> zipperRows = metricProjector.projectAssetZipper(
                List.of(def), secIds, bizDate, bizDate);
        return HoldingAllocationCalc.assetCategoryIndex(zipperRows, bizDate, dim.name());
    }

    private List<AssetZipperRow> loadAssetZipperRows(List<MetricDefDto> assetDefs,
            List<HoldingProjectedRow> pageRows, LocalDate startDate, LocalDate endDate) {
        if (assetDefs.isEmpty()) {
            return List.of();
        }
        List<String> secIds = pageRows.stream().filter(Objects::nonNull)
                .map(HoldingProjectedRow::secId).filter(Objects::nonNull)
                .map(String::trim).filter(id -> !id.isEmpty()).distinct().toList();
        if (secIds.isEmpty()) {
            return List.of();
        }
        LocalDate minDate = pageRows.stream().map(HoldingProjectedRow::bizDate)
                .filter(Objects::nonNull).min(LocalDate::compareTo).orElse(startDate);
        LocalDate maxDate = pageRows.stream().map(HoldingProjectedRow::bizDate)
                .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(endDate);
        List<AssetZipperRow> rows = metricProjector.projectAssetZipper(
                assetDefs, secIds, minDate, maxDate);
        return rows == null ? List.of() : rows;
    }

    private Map<String, BigDecimal> loadNetAssets(List<String> portIds, LocalDate bizDate) {
        return HoldingAllocationCalc.indexNetAssets(holdingCkMapper.findNetAssets(portIds, bizDate));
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

    private List<String> normalizePortIds(List<String> portIds) {
        if (portIds == null || portIds.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        for (String portId : portIds) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
            }
            distinct.add(portId);
        }
        if (distinct.size() > PortfolioAccessPolicy.MAX_BATCH_PORTFOLIOS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单次最多支持查询 20 个组合");
        }
        return List.copyOf(distinct);
    }

    private void requireBizDate(LocalDate bizDate) {
        if (bizDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizDate 不能为空");
        }
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 和 endDate 不能为空");
        }
        if (startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) > MAX_RANGE_DAYS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间跨度不能超过 366 天");
        }
    }

    private void validatePaging(int page, int size) {
        if (page < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "size 必须在 1~200 之间");
        }
    }

    private static String normalizeCategoryFilter(String category) {
        return category == null || category.isBlank() ? null : category.trim();
    }
}
