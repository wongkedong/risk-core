package com.risk.platform.report.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理端台账详情 DTO、版本快照 DTO 与保存草稿入参。
 */
public record AdminReportDto(
        String reportCode,
        String reportName,
        String sqlTemplate,
        ReportDateMode dateMode,
        List<ReportEnrichmentType> enrichmentTypes,
        List<ReportConfigModels.ReportFilterDef> filters,
        List<ReportConfigModels.ReportColumnDef> columns,
        ReportConfigModels.ReportMenuConfig menuConfig,
        String status,
        Integer publishedVersionNo,
        String lastDryRunHash,
        String remark,
        String updatedBy,
        LocalDateTime updatedAt
) {

    /** 不可变发布快照 DTO。 */
    public record ReportVersionDto(
            Integer versionNo,
            String reportCode,
            String reportName,
            String sqlTemplate,
            ReportDateMode dateMode,
            List<ReportEnrichmentType> enrichmentTypes,
            List<ReportConfigModels.ReportFilterDef> filters,
            List<ReportConfigModels.ReportColumnDef> columns,
            ReportConfigModels.ReportMenuConfig menuConfig,
            String remark,
            String publishedBy,
            LocalDateTime publishedAt
    ) {
    }

    /** 台账草稿新增/编辑入参。 */
    public record SaveReportDraftRequest(
            @Pattern(regexp = "^[a-z][a-z0-9_]{1,63}$",
                    message = "reportCode 仅允许小写字母开头的字母数字下划线，长度 2-64")
            String reportCode,
            @Size(max = 128, message = "reportName 长度不能超过 128")
            String reportName,
            @Size(max = 20000, message = "sqlTemplate 长度不能超过 20000")
            String sqlTemplate,
            String dateMode,
            List<ReportEnrichmentType> enrichmentTypes,
            List<ReportConfigModels.ReportFilterDef> filters,
            List<ReportConfigModels.ReportColumnDef> columns,
            ReportConfigModels.ReportMenuConfig menuConfig,
            @Size(max = 512, message = "remark 长度不能超过 512")
            String remark
    ) {
    }
}
