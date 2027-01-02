package com.risk.platform.report.sync;

import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.service.ReportConfigCodec;
import com.risk.platform.report.sync.ReportSyncDtos.ReportFieldDiffDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportPortableConfigDto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 纯计算差异器：逐项比对基础属性、补齐类型、筛选、列与菜单挂载配置。
 */
public class ReportDiffCalculator {

    public List<ReportFieldDiffDto> diff(SysReportDefEntity existing, ReportPortableConfigDto incoming) {
        List<ReportFieldDiffDto> diffs = new ArrayList<>();
        addTextDiff(diffs, "reportName", "台账名称",
                normalizeText(existing.getReportName()), normalizeText(incoming.reportName()));
        addTextDiff(diffs, "dateMode", "日期模式",
                normalizeMode(existing.getDateMode()), normalizeMode(incoming.dateMode()));
        addJsonDiff(diffs, "enrichmentTypes", "内存补齐类型",
                ReportConfigCodec.parseEnrichmentTypes(existing.getEnrichmentTypesJson()).stream()
                        .map(Enum::name).toList(),
                normalizeEnrichments(incoming.enrichmentTypes()));
        addJsonDiff(diffs, "filters", "筛选配置",
                ReportConfigCodec.parseFilters(existing.getFiltersJson()),
                incoming.filters() == null ? List.of() : incoming.filters());
        addJsonDiff(diffs, "columns", "列配置",
                ReportConfigCodec.parseColumns(existing.getColumnsJson()),
                incoming.columns() == null ? List.of() : incoming.columns());
        ReportMenuConfig oldMenu = ReportConfigCodec.parseMenuConfig(existing.getMenuConfigJson());
        addJsonDiff(diffs, "menuConfig", "菜单挂载配置", oldMenu, incoming.menuConfig());
        addTextDiff(diffs, "remark", "备注",
                normalizeText(existing.getRemark()), normalizeText(incoming.remark()));
        return List.copyOf(diffs);
    }

    private void addTextDiff(List<ReportFieldDiffDto> diffs, String field, String label,
                             String oldValue, String newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            diffs.add(new ReportFieldDiffDto(field, label, oldValue, newValue));
        }
    }

    private void addJsonDiff(List<ReportFieldDiffDto> diffs, String field, String label,
                             Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            diffs.add(new ReportFieldDiffDto(field, label,
                    ReportConfigCodec.write(oldValue), ReportConfigCodec.write(newValue)));
        }
    }

    private List<String> normalizeEnrichments(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String value : raw) {
            if (value == null) {
                values.add(null);
            } else {
                values.add(value.trim().toUpperCase(Locale.ROOT));
            }
        }
        return values;
    }

    private String normalizeMode(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
