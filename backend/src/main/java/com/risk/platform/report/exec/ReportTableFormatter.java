package com.risk.platform.report.exec;

import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.service.DictService;
import com.risk.platform.export.ExportValueFormatter;
import com.risk.platform.export.StreamingCsvWriter;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.exec.ReportPublishedCache.PublishedReport;
import com.risk.platform.report.exec.TabularDtos.TabularColumnMeta;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 台账输出列组装与单元格格式化：按快照列元数据格式化 BigDecimal，导出时按字典翻译中文标签。
 */
@Component
public class ReportTableFormatter {

    private final ReportEnrichmentHelper enrichmentHelper;
    private final DictService dictService;

    public ReportTableFormatter(ReportEnrichmentHelper enrichmentHelper, DictService dictService) {
        this.enrichmentHelper = enrichmentHelper;
        this.dictService = dictService;
    }

    List<ReportColumnDef> resolveColumns(PublishedReport report, List<String> resultKeys,
                                         List<Map<String, Object>> rows) {
        List<ReportColumnDef> columns = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        if (report.columns() != null) {
            for (ReportColumnDef def : report.columns()) {
                if (def == null || def.columnKey() == null || def.columnKey().isBlank()) {
                    continue;
                }
                if (taken.add(def.columnKey().trim().toUpperCase(Locale.ROOT))) {
                    columns.add(def);
                }
            }
        }
        if (resultKeys != null) {
            for (String key : resultKeys) {
                String normalized = key.toUpperCase(Locale.ROOT);
                if (taken.add(normalized)) {
                    columns.add(defaultColumn(normalized, rows));
                }
            }
        }
        for (ReportColumnDef extra : enrichmentHelper.extraColumns(
                report.enrichmentTypes(), new HashSet<>(taken))) {
            if (taken.add(extra.columnKey().toUpperCase(Locale.ROOT))) {
                columns.add(extra);
            }
        }
        return List.copyOf(columns);
    }

    List<TabularColumnMeta> toMetas(List<ReportColumnDef> columns) {
        List<TabularColumnMeta> metas = new ArrayList<>(columns.size());
        for (ReportColumnDef column : columns) {
            metas.add(new TabularColumnMeta(
                    column.columnKey(),
                    column.title() == null || column.title().isBlank()
                            ? column.columnKey() : column.title(),
                    column.formatType() == null || column.formatType().isBlank()
                            ? "TEXT" : column.formatType(),
                    column.decimalPlaces() == null ? 2 : column.decimalPlaces(),
                    column.dictType(),
                    column.visible() == null || column.visible()));
        }
        return List.copyOf(metas);
    }

    List<List<String>> formatRows(List<Map<String, Object>> rows, List<ReportColumnDef> columns,
                                  Map<String, Map<String, String>> dictIndex,
                                  boolean translateDict) {
        List<List<String>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            result.add(formatRow(row, columns, dictIndex, translateDict));
        }
        return List.copyOf(result);
    }

    List<String> headerTitles(List<ReportColumnDef> columns) {
        return columns.stream()
                .map(column -> column.title() == null || column.title().isBlank()
                        ? column.columnKey() : column.title())
                .toList();
    }

    long writeBatch(StreamingCsvWriter writer, List<Map<String, Object>> rows,
                    List<ReportColumnDef> columns,
                    Map<String, Map<String, String>> dictIndex) throws IOException {
        for (Map<String, Object> row : rows) {
            List<String> cells = formatRow(row, columns, dictIndex, true).stream()
                    .map(cell -> cell == null || cell.isBlank()
                            ? ExportValueFormatter.EMPTY : cell)
                    .toList();
            writer.writeRow(cells);
        }
        writer.flush();
        return rows.size();
    }

    Map<String, Map<String, String>> loadDictIndex() {
        Map<String, Map<String, String>> index = new HashMap<>();
        List<DictGroupDto> groups = dictService.listEnabledGroups();
        if (groups == null) {
            return index;
        }
        for (DictGroupDto group : groups) {
            if (group == null || group.getDictType() == null) {
                continue;
            }
            Map<String, String> labels = new HashMap<>();
            if (group.getItems() != null) {
                for (DictItemDto item : group.getItems()) {
                    if (item != null && item.getDictCode() != null) {
                        labels.put(item.getDictCode(), item.getDictLabel() == null
                                ? item.getDictCode() : item.getDictLabel());
                    }
                }
            }
            index.put(group.getDictType(), labels);
        }
        return index;
    }

    private ReportColumnDef defaultColumn(String key, List<Map<String, Object>> rows) {
        Object sample = null;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object value = row.get(key);
                if (value != null) {
                    sample = value;
                    break;
                }
            }
        }
        String formatType = ReportValueFormatter.inferFormatType(key, sample);
        return new ReportColumnDef(key, key, formatType, 2, null, true);
    }

    private List<String> formatRow(Map<String, Object> row, List<ReportColumnDef> columns,
                                   Map<String, Map<String, String>> dictIndex,
                                   boolean translateDict) {
        List<String> cells = new ArrayList<>(columns.size());
        for (ReportColumnDef column : columns) {
            String key = column.columnKey().trim().toUpperCase(Locale.ROOT);
            cells.add(ReportValueFormatter.format(row.get(key), column, dictIndex, translateDict));
        }
        // 查询协议允许空单元格（前端展示为 --），因此不能使用拒绝 null 元素的 List.copyOf
        return Collections.unmodifiableList(cells);
    }
}
