package com.risk.platform.report.entity;

import java.time.LocalDateTime;

/**
 * sys_report_def 台账工作草稿实体。
 */
public class SysReportDefEntity {

    private String reportCode;
    private String reportName;
    private String sqlTemplate;
    private String dateMode;
    private String enrichmentTypesJson;
    private String filtersJson;
    private String columnsJson;
    private String menuConfigJson;
    private String status;
    private Integer publishedVersionNo;
    private String lastDryRunHash;
    private String remark;
    private String updatedBy;
    private LocalDateTime updatedAt;

    public String getReportCode() {
        return reportCode;
    }

    public void setReportCode(String reportCode) {
        this.reportCode = reportCode;
    }

    public String getReportName() {
        return reportName;
    }

    public void setReportName(String reportName) {
        this.reportName = reportName;
    }

    public String getSqlTemplate() {
        return sqlTemplate;
    }

    public void setSqlTemplate(String sqlTemplate) {
        this.sqlTemplate = sqlTemplate;
    }

    public String getDateMode() {
        return dateMode;
    }

    public void setDateMode(String dateMode) {
        this.dateMode = dateMode;
    }

    public String getEnrichmentTypesJson() {
        return enrichmentTypesJson;
    }

    public void setEnrichmentTypesJson(String enrichmentTypesJson) {
        this.enrichmentTypesJson = enrichmentTypesJson;
    }

    public String getFiltersJson() {
        return filtersJson;
    }

    public void setFiltersJson(String filtersJson) {
        this.filtersJson = filtersJson;
    }

    public String getColumnsJson() {
        return columnsJson;
    }

    public void setColumnsJson(String columnsJson) {
        this.columnsJson = columnsJson;
    }

    public String getMenuConfigJson() {
        return menuConfigJson;
    }

    public void setMenuConfigJson(String menuConfigJson) {
        this.menuConfigJson = menuConfigJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(Integer publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public String getLastDryRunHash() {
        return lastDryRunHash;
    }

    public void setLastDryRunHash(String lastDryRunHash) {
        this.lastDryRunHash = lastDryRunHash;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
