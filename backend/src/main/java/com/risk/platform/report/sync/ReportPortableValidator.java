package com.risk.platform.report.sync;

import com.risk.common.BizException;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.dto.ReportEnrichmentType;
import com.risk.platform.report.linter.CkSqlLinter;
import com.risk.platform.report.service.ReportDraftNormalizer;
import com.risk.platform.report.sync.ReportSyncDtos.ReportPortableConfigDto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 可移植台账配置校验与归一化器：逐项收集中文错误原因，供预检与导入复用。
 */
public class ReportPortableValidator {

    public PreparedPortable prepare(ReportPortableConfigDto portable, List<String> errors) {
        String code = normalizeText(portable.reportCode());
        if (code == null) {
            errors.add("reportCode 不能为空");
        } else if (!code.matches("^[a-z][a-z0-9_]{1,63}$")) {
            errors.add("reportCode 仅允许小写字母开头的字母数字下划线，长度 2-64");
        }
        String name = normalizeText(portable.reportName());
        if (name == null) {
            errors.add("reportName 不能为空");
        }
        String sql = normalizeText(portable.sqlTemplate());
        if (sql == null) {
            errors.add("sqlTemplate 不能为空");
        }
        ReportDateMode dateMode = null;
        try {
            dateMode = ReportDateMode.fromValue(portable.dateMode());
        } catch (BizException ex) {
            errors.add(ex.getMessage());
        }
        if (sql != null && dateMode != null) {
            errors.addAll(CkSqlLinter.lint(sql, dateMode));
        }
        ReportMenuConfig menuConfig = null;
        try {
            menuConfig = ReportDraftNormalizer.normalizeMenuConfig(
                    code == null ? "" : code, name == null ? "" : name, portable.menuConfig());
        } catch (BizException ex) {
            errors.add(ex.getMessage());
        }
        List<ReportEnrichmentType> enrichments = parseEnrichments(portable.enrichmentTypes(), errors);
        List<ReportFilterDef> filters = normalizeFilters(portable.filters(), errors);
        List<ReportColumnDef> columns = normalizeColumns(portable.columns(), errors);
        String remark = normalizeText(portable.remark());
        return new PreparedPortable(code, name, sql, dateMode, enrichments, filters,
                columns, menuConfig, remark);
    }

    private List<ReportEnrichmentType> parseEnrichments(List<String> raw, List<String> errors) {
        if (raw == null) {
            return List.of();
        }
        LinkedHashSet<ReportEnrichmentType> values = new LinkedHashSet<>();
        for (String item : raw) {
            if (item == null || item.isBlank()) {
                errors.add("enrichmentTypes 不能包含空值");
                continue;
            }
            try {
                values.add(ReportEnrichmentType.valueOf(item.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                errors.add("不支持的内存补齐类型: " + item);
            }
        }
        return List.copyOf(values);
    }

    private List<ReportFilterDef> normalizeFilters(List<ReportFilterDef> raw, List<String> errors) {
        try {
            return ReportDraftNormalizer.normalizeFilters(raw);
        } catch (BizException ex) {
            errors.add(ex.getMessage());
            return List.of();
        }
    }

    private List<ReportColumnDef> normalizeColumns(List<ReportColumnDef> raw, List<String> errors) {
        try {
            return ReportDraftNormalizer.normalizeColumns(raw);
        } catch (BizException ex) {
            errors.add(ex.getMessage());
            return List.of();
        }
    }

    public String normalizeText(String value) {
        return ReportDraftNormalizer.isBlank(value) ? null : value.trim();
    }

    public record PreparedPortable(
            String reportCode,
            String reportName,
            String sqlTemplate,
            ReportDateMode dateMode,
            List<ReportEnrichmentType> enrichmentTypes,
            List<ReportFilterDef> filters,
            List<ReportColumnDef> columns,
            ReportMenuConfig menuConfig,
            String remark
    ) {
    }
}
