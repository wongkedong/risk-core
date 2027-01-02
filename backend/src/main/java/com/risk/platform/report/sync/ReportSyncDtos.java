package com.risk.platform.report.sync;

import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;

import java.util.List;

/**
 * 配置同步强类型协议集合（零 Map&lt;String, Object&gt; 契约）。
 */
public final class ReportSyncDtos {

    private ReportSyncDtos() {
    }

    /** 导出请求：勾选待导出的台账编码列表。 */
    public record ReportSyncExportRequest(List<String> reportCodes) {
    }

    /** 可移植配置包：跨环境传输的顶层 JSON 结构。 */
    public record ReportSyncPackageDto(
            String schemaVersion,
            String exportedAt,
            List<ReportPortableConfigDto> reports
    ) {
    }

    /** 单个台账的可移植配置（剥离环境 ID、操作人、版本号与历史快照）。 */
    public record ReportPortableConfigDto(
            String reportCode,
            String reportName,
            String sqlTemplate,
            String dateMode,
            List<String> enrichmentTypes,
            List<ReportFilterDef> filters,
            List<ReportColumnDef> columns,
            ReportMenuConfig menuConfig,
            String remark,
            String sourceState
    ) {
    }

    /** 结构化字段差异项。 */
    public record ReportFieldDiffDto(
            String field,
            String fieldLabel,
            String oldValue,
            String newValue
    ) {
    }

    /** 单条台账的目标环境预检与 Diff 结果。 */
    public record ReportSyncDiffItemDto(
            String reportCode,
            String reportName,
            ReportSyncStatus status,
            List<String> validationErrors,
            List<ReportFieldDiffDto> fieldDiffs,
            String oldSql,
            String newSql
    ) {
    }

    /** 选择性导入请求：用户勾选台账编码 + 原始配置包。 */
    public record ReportSyncApplyRequest(
            List<String> selectedReportCodes,
            ReportSyncPackageDto reportPackage
    ) {
    }

    /** 选择性导入结果。 */
    public record ReportSyncApplyResultDto(
            int appliedCount,
            int createdCount,
            int updatedCount,
            List<String> appliedReportCodes
    ) {
    }
}
