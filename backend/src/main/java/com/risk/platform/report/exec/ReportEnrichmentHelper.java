package com.risk.platform.report.exec;

import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportEnrichmentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 声明式 Java 内存补齐：PORTFOLIO_NAME 批量查组合名、ASSET_BASIC 批量查 dwd_ast_info，全程零 CK JOIN。
 */
@Component
public class ReportEnrichmentHelper {

    static final String COL_PORT_NAME = "PORT_NAME";
    static final String COL_SEC_NAME = "SEC_NAME";
    static final String COL_SEC_TYPE = "SEC_TYPE";
    static final String COL_CUSTOMER_NAME = "CUSTOMER_NAME";

    private static final List<MetricDefDto> ASSET_DEFS = List.of(
            assetDef(COL_SEC_NAME, "证券简称", 1),
            assetDef(COL_SEC_TYPE, "资产大类", 2),
            assetDef(COL_CUSTOMER_NAME, "发行人", 3)
    );

    private final MetaService metaService;
    private final CkMetricProjector ckMetricProjector;

    public ReportEnrichmentHelper(MetaService metaService, CkMetricProjector ckMetricProjector) {
        this.metaService = metaService;
        this.ckMetricProjector = ckMetricProjector;
    }

    /** 计算当前快照启用且源结果中不存在的补齐列，按固定顺序追加。 */
    public List<ReportColumnDef> extraColumns(List<ReportEnrichmentType> types, Set<String> existingKeys) {
        if (types == null || types.isEmpty()) {
            return List.of();
        }
        Set<ReportEnrichmentType> enabled = new LinkedHashSet<>(types);
        Set<String> taken = new LinkedHashSet<>();
        if (existingKeys != null) {
            existingKeys.forEach(key -> taken.add(key.toUpperCase(Locale.ROOT)));
        }
        List<ReportColumnDef> extras = new ArrayList<>();
        if (enabled.contains(ReportEnrichmentType.PORTFOLIO_NAME)) {
            addIfAbsent(extras, taken, new ReportColumnDef(
                    COL_PORT_NAME, "组合名称", "TEXT", 0, null, true));
        }
        if (enabled.contains(ReportEnrichmentType.ASSET_BASIC)) {
            addIfAbsent(extras, taken, new ReportColumnDef(
                    COL_SEC_NAME, "证券简称", "TEXT", 0, null, true));
            addIfAbsent(extras, taken, new ReportColumnDef(
                    COL_SEC_TYPE, "资产大类", "TEXT", 0, null, true));
            addIfAbsent(extras, taken, new ReportColumnDef(
                    COL_CUSTOMER_NAME, "发行人", "TEXT", 0, null, true));
        }
        return List.copyOf(extras);
    }

    /** 对当前批次行原地补齐声明式字段。 */
    public void enrich(List<Map<String, Object>> rows, List<ReportEnrichmentType> types,
                       LocalDate startDate, LocalDate endDate, LocalDate fallbackDate) {
        if (rows == null || rows.isEmpty() || types == null || types.isEmpty()) {
            return;
        }
        Set<ReportEnrichmentType> enabled = new LinkedHashSet<>(types);
        if (enabled.contains(ReportEnrichmentType.PORTFOLIO_NAME)) {
            fillPortfolioNames(rows);
        }
        if (enabled.contains(ReportEnrichmentType.ASSET_BASIC)) {
            fillAssetBasic(rows, startDate, endDate, fallbackDate);
        }
    }

    private void fillPortfolioNames(List<Map<String, Object>> rows) {
        Set<String> portIds = extractDistinct(rows, "PORT_ID");
        if (portIds.isEmpty()) {
            return;
        }
        Map<String, String> names = new HashMap<>();
        List<PortfolioItemDto> portfolios = metaService.listPortfolios(null);
        if (portfolios != null) {
            for (PortfolioItemDto item : portfolios) {
                if (item != null && item.getPortId() != null && !item.getPortId().isBlank()) {
                    names.put(item.getPortId().trim(), item.getPortName());
                }
            }
        }
        for (Map<String, Object> row : rows) {
            String portId = text(row.get("PORT_ID"));
            if (portId != null) {
                putIfBlank(row, COL_PORT_NAME, names.get(portId));
            }
        }
    }

    private void fillAssetBasic(List<Map<String, Object>> rows, LocalDate startDate,
                                LocalDate endDate, LocalDate fallbackDate) {
        Set<String> secIds = extractDistinct(rows, "SEC_ID");
        if (secIds.isEmpty()) {
            return;
        }
        LocalDate minDate = startDate != null ? startDate : fallbackDate;
        LocalDate maxDate = endDate != null ? endDate : fallbackDate;
        if (minDate == null || maxDate == null) {
            return;
        }
        List<AssetZipperRow> zippers = ckMetricProjector.projectAssetZipper(
                ASSET_DEFS, secIds, minDate, maxDate);
        if (zippers == null || zippers.isEmpty()) {
            return;
        }
        Map<String, List<AssetZipperRow>> bySecId = new LinkedHashMap<>();
        for (AssetZipperRow row : zippers) {
            if (row != null && row.secId() != null) {
                bySecId.computeIfAbsent(row.secId().trim(), key -> new ArrayList<>()).add(row);
            }
        }
        for (Map<String, Object> row : rows) {
            String secId = text(row.get("SEC_ID"));
            if (secId == null) {
                continue;
            }
            List<AssetZipperRow> candidates = bySecId.get(secId);
            if (candidates == null || candidates.isEmpty()) {
                continue;
            }
            AssetZipperRow matched = matchZipper(candidates, resolveRowDate(row, fallbackDate));
            if (matched == null) {
                continue;
            }
            Map<String, MetricValueItem> items = indexItems(matched.items());
            putIfBlank(row, COL_SEC_NAME, metricText(items.get(COL_SEC_NAME)));
            putIfBlank(row, COL_SEC_TYPE, metricText(items.get(COL_SEC_TYPE)));
            putIfBlank(row, COL_CUSTOMER_NAME, metricText(items.get(COL_CUSTOMER_NAME)));
        }
    }

    private Set<String> extractDistinct(List<Map<String, Object>> rows, String key) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            String value = text(row.get(key));
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private Map<String, MetricValueItem> indexItems(List<MetricValueItem> items) {
        Map<String, MetricValueItem> index = new HashMap<>();
        if (items != null) {
            for (MetricValueItem item : items) {
                if (item != null && item.metricCode() != null) {
                    index.put(item.metricCode().trim().toUpperCase(Locale.ROOT), item);
                }
            }
        }
        return index;
    }

    private String metricText(MetricValueItem item) {
        if (item == null) {
            return null;
        }
        if (item.textValue() != null) {
            return item.textValue();
        }
        return item.numericValue() == null ? null : item.numericValue().toPlainString();
    }

    private AssetZipperRow matchZipper(List<AssetZipperRow> candidates, LocalDate date) {
        if (date == null) {
            return candidates.get(0);
        }
        for (AssetZipperRow row : candidates) {
            boolean startOk = row.startDate() == null || !row.startDate().isAfter(date);
            boolean endOk = row.endDate() == null || !row.endDate().isBefore(date);
            if (startOk && endOk) {
                return row;
            }
        }
        return null;
    }

    private LocalDate resolveRowDate(Map<String, Object> row, LocalDate fallbackDate) {
        for (String key : List.of("VALID_DATE", "TRAN_DATE", "BIZ_DATE", "DATE", "TRADE_DATE", "SETTLE_DATE")) {
            LocalDate date = toLocalDate(row.get(key));
            if (date != null) {
                return date;
            }
        }
        return fallbackDate;
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        String text = String.valueOf(value).trim();
        if (text.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(text.substring(0, 10));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private void putIfBlank(Map<String, Object> row, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        String current = text(row.get(key));
        if (current == null || current.isBlank()) {
            row.put(key, value);
        }
    }

    private void addIfAbsent(List<ReportColumnDef> extras, Set<String> takenKeys,
                             ReportColumnDef column) {
        String key = column.columnKey().toUpperCase(Locale.ROOT);
        if (takenKeys.add(key)) {
            extras.add(column);
        }
    }

    private String text(Object value) {
        if (value == null) {
            return null;
        }
        String text = value instanceof BigDecimal decimal
                ? decimal.toPlainString() : String.valueOf(value);
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static MetricDefDto assetDef(String code, String name, int sortOrder) {
        return new MetricDefDto(code, name, "ASSET_BASIC", "资产基础", "ASSET_BASIC",
                "TEXT", 0, "", 0, "", sortOrder, "DIRECT_COLUMN", "dwd_ast_info", code, "TEXT");
    }
}
