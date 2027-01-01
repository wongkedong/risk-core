package com.risk.analytics.holding.service;

import com.risk.analytics.holding.dto.AllocationDimension;
import com.risk.analytics.holding.dto.HoldingChangeDto;
import com.risk.analytics.holding.dto.HoldingChangeTradeRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.mapper.ck.HoldingTradeCkMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 持仓变动服务：双截面 Diff 编排与直投交易下钻（两步分类过滤、零 CK JOIN、强制分页）。
 */
@Service
public class HoldingChangeService {

    private static final long MAX_RANGE_DAYS = 366L;
    private static final int MAX_PAGE_SIZE = 200;

    private final HoldingCkMapper holdingCkMapper;
    private final HoldingTradeCkMapper holdingTradeCkMapper;
    private final CkMetricProjector metricProjector;
    private final PortfolioAccessPolicy portfolioAccessPolicy;
    private final MetaService metaService;

    public HoldingChangeService(HoldingCkMapper holdingCkMapper,
            HoldingTradeCkMapper holdingTradeCkMapper, CkMetricProjector metricProjector,
            PortfolioAccessPolicy portfolioAccessPolicy, MetaService metaService) {
        this.holdingCkMapper = holdingCkMapper;
        this.holdingTradeCkMapper = holdingTradeCkMapper;
        this.metricProjector = metricProjector;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
        this.metaService = metaService;
    }

    public HoldingChangeDto getChanges(List<String> portIds, LocalDate startDate, LocalDate endDate,
            String penetrationMode, String dimension) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        PenetrationMode mode = PenetrationMode.parse(penetrationMode);
        AllocationDimension dim = AllocationDimension.parse(dimension);
        List<HoldingItemDto> startRows = loadHoldings(normalized, startDate, mode);
        List<HoldingItemDto> endRows = loadHoldings(normalized, endDate, mode);
        Map<String, String> startCategories = Map.of();
        Map<String, String> endCategories = Map.of();
        if (dim.usesAssetTable()) {
            List<String> secIds = collectSecIds(startRows, endRows);
            List<AssetZipperRow> zipperRows = secIds.isEmpty() ? List.of()
                    : safeZipper(metricProjector.projectAssetZipper(
                            List.of(HoldingSeriesCalc.assetMetricDef(dim)), secIds, startDate, endDate));
            startCategories = HoldingAllocationCalc.assetCategoryIndex(zipperRows, startDate, dim.name());
            endCategories = HoldingAllocationCalc.assetCategoryIndex(zipperRows, endDate, dim.name());
        }
        return HoldingChangeCalc.diff(startRows, endRows, startDate, endDate, mode, dim,
                startCategories, endCategories);
    }

    public PageResult<HoldingChangeTradeRowDto> getChangeTrades(List<String> portIds, LocalDate startDate,
            LocalDate endDate, String dimension, String category, int page, int size) {
        portfolioAccessPolicy.assertCanAccessAll(portIds);
        List<String> normalized = normalizePortIds(portIds);
        validateRange(startDate, endDate);
        AllocationDimension dim = AllocationDimension.parse(dimension);
        validatePaging(page, size);
        String target = requireCategory(category);
        if (dim.usesAssetTable()) {
            return assetTrades(normalized, startDate, endDate, dim, target, page, size);
        }
        if (dim == AllocationDimension.CURRENCY) {
            return currencyTrades(normalized, startDate, endDate, target, page, size);
        }
        return accountClassTrades(normalized, startDate, endDate, target, page, size);
    }

    private PageResult<HoldingChangeTradeRowDto> assetTrades(List<String> portIds, LocalDate startDate,
            LocalDate endDate, AllocationDimension dim, String category, int page, int size) {
        List<String> candidateSecIds = safeIds(
                holdingTradeCkMapper.findDistinctTradeSecIds(portIds, startDate, endDate));
        if (candidateSecIds.isEmpty()) {
            return PageResult.empty(page, size);
        }
        List<MetricDefDto> defs = new ArrayList<>();
        defs.add(HoldingSeriesCalc.assetMetricDef(dim));
        defs.addAll(HoldingChangeCalc.nameMetricDefs());
        List<AssetZipperRow> zipperRows = safeZipper(
                metricProjector.projectAssetZipper(defs, candidateSecIds, startDate, endDate));
        List<String> matchedSecIds = HoldingChangeCalc.matchSecIdsByCategory(
                candidateSecIds, zipperRows, dim.name(), category);
        if (matchedSecIds.isEmpty()) {
            return PageResult.empty(page, size);
        }
        return secIdTrades(portIds, startDate, endDate, matchedSecIds, page, size,
                HoldingChangeCalc.secNameIndex(zipperRows));
    }

    private PageResult<HoldingChangeTradeRowDto> accountClassTrades(List<String> portIds, LocalDate startDate,
            LocalDate endDate, String category, int page, int size) {
        boolean unclassified = HoldingAllocationCalc.UNCLASSIFIED.equals(category);
        List<String> matchedSecIds = safeIds(holdingTradeCkMapper.findHoldingSecIdsByAccountClass(
                portIds, startDate, endDate, unclassified ? null : category, unclassified));
        if (matchedSecIds.isEmpty()) {
            return PageResult.empty(page, size);
        }
        return secIdTrades(portIds, startDate, endDate, matchedSecIds, page, size, null);
    }

    private PageResult<HoldingChangeTradeRowDto> secIdTrades(List<String> portIds, LocalDate startDate,
            LocalDate endDate, List<String> matchedSecIds, int page, int size,
            Map<String, String> preloadedNames) {
        long total = holdingTradeCkMapper.countTradesBySecIds(portIds, startDate, endDate, matchedSecIds);
        if (total <= 0L) {
            return PageResult.of(List.of(), page, size, 0L);
        }
        List<HoldingChangeTradeRowDto> rows = holdingTradeCkMapper.findTradesBySecIds(
                portIds, startDate, endDate, matchedSecIds, size, offset(page, size));
        Map<String, String> secNames = preloadedNames != null || rows == null || rows.isEmpty()
                ? preloadedNames : loadSecNames(rows, startDate, endDate);
        return finalizeRows(rows, page, size, total, secNames == null ? Map.of() : secNames);
    }

    private PageResult<HoldingChangeTradeRowDto> currencyTrades(List<String> portIds, LocalDate startDate,
            LocalDate endDate, String category, int page, int size) {
        boolean unclassified = HoldingAllocationCalc.UNCLASSIFIED.equals(category);
        String currency = unclassified ? null : category;
        long total = holdingTradeCkMapper.countTradesByCurrency(
                portIds, startDate, endDate, currency, unclassified);
        if (total <= 0L) {
            return PageResult.empty(page, size);
        }
        List<HoldingChangeTradeRowDto> rows = holdingTradeCkMapper.findTradesByCurrency(
                portIds, startDate, endDate, currency, unclassified, size, offset(page, size));
        Map<String, String> secNames = rows == null || rows.isEmpty()
                ? Map.of() : loadSecNames(rows, startDate, endDate);
        return finalizeRows(rows, page, size, total, secNames);
    }

    private Map<String, String> loadSecNames(List<HoldingChangeTradeRowDto> rows,
                                             LocalDate startDate, LocalDate endDate) {
        Set<String> secIds = new LinkedHashSet<>();
        for (HoldingChangeTradeRowDto row : rows) {
            if (row != null && row.getSecId() != null && !row.getSecId().isBlank()) {
                secIds.add(row.getSecId().trim());
            }
        }
        if (secIds.isEmpty()) {
            return Map.of();
        }
        return HoldingChangeCalc.secNameIndex(metricProjector.projectAssetZipper(
                HoldingChangeCalc.nameMetricDefs(), List.copyOf(secIds), startDate, endDate));
    }

    private PageResult<HoldingChangeTradeRowDto> finalizeRows(List<HoldingChangeTradeRowDto> rows,
            int page, int size, long total, Map<String, String> secNames) {
        if (rows == null || rows.isEmpty()) {
            return PageResult.of(List.of(), page, size, total);
        }
        Map<String, String> portNames = loadPortNames();
        for (HoldingChangeTradeRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getPortId() != null) {
                row.setPortName(portNames.get(row.getPortId()));
            }
            String secId = row.getSecId();
            String secName = secId == null ? null : secNames.get(secId.trim());
            row.setSecName(secName == null || secName.isBlank() ? secId : secName);
        }
        return PageResult.of(rows, page, size, total);
    }

    private List<HoldingItemDto> loadHoldings(List<String> portIds, LocalDate bizDate, PenetrationMode mode) {
        List<HoldingItemDto> rows = holdingCkMapper.findHoldings(portIds, bizDate, mode.penetrateTypes());
        return rows == null ? List.of() : rows;
    }

    private List<String> collectSecIds(List<HoldingItemDto> startRows, List<HoldingItemDto> endRows) {
        Set<String> ids = new LinkedHashSet<>();
        for (List<HoldingItemDto> rows : List.of(startRows, endRows)) {
            for (HoldingItemDto row : rows) {
                if (row != null && row.getSecId() != null && !row.getSecId().isBlank()) {
                    ids.add(row.getSecId().trim());
                }
            }
        }
        return List.copyOf(ids);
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

    private static List<AssetZipperRow> safeZipper(List<AssetZipperRow> rows) {
        return rows == null ? List.of() : rows;
    }

    private static List<String> safeIds(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).map(String::trim)
                .filter(id -> !id.isEmpty()).distinct().toList();
    }

    private static long offset(int page, int size) {
        return (long) (page - 1) * size;
    }

    private static List<String> normalizePortIds(List<String> portIds) {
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

    private static void validateRange(LocalDate startDate, LocalDate endDate) {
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

    private static void validatePaging(int page, int size) {
        if (page < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "size 必须在 1~200 之间");
        }
    }

    private static String requireCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "category 不能为空");
        }
        return category.trim();
    }
}
