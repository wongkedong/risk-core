package com.risk.platform.report.entity;

import java.time.LocalDateTime;

/**
 * sys_report_version 不可变发布快照实体。
 */
public class SysReportVersionEntity {

    private Long id;
    private String reportCode;
    private Integer versionNo;
    private String reportName;
    private String sqlTemplate;
    private String dateMode;
    private String enrichmentTypesJson;
    private String filtersJson;
    private String columnsJson;
    private String menuConfigJson;
    private String remark;
    private String publishedBy;
    private LocalDateTime publishedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReportCode() {
        return reportCode;
    }

    public void setReportCode(String reportCode) {
        this.reportCode = reportCode;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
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

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getPublishedBy() {
        return publishedBy;
    }

    public void setPublishedBy(String publishedBy) {
        this.publishedBy = publishedBy;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }
}
