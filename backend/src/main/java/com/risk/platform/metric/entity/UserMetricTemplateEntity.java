package com.risk.platform.metric.entity;

import java.time.LocalDateTime;

/**
 * user_metric_template 行实体。
 */
public class UserMetricTemplateEntity {

    private Long id;
    private String moduleKey;
    private String templateName;
    private String scope;
    private Long ownerUserId;
    private Integer isSystemDefault;
    private String metricCodesJson;
    private String trendMetricCodesJson;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getModuleKey() {
        return moduleKey;
    }

    public void setModuleKey(String moduleKey) {
        this.moduleKey = moduleKey;
    }

    public String getTemplateName() {
        return templateName;
    }

    public void setTemplateName(String templateName) {
        this.templateName = templateName;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public Integer getIsSystemDefault() {
        return isSystemDefault;
    }

    public void setIsSystemDefault(Integer isSystemDefault) {
        this.isSystemDefault = isSystemDefault;
    }

    public String getMetricCodesJson() {
        return metricCodesJson;
    }

    public void setMetricCodesJson(String metricCodesJson) {
        this.metricCodesJson = metricCodesJson;
    }

    public String getTrendMetricCodesJson() {
        return trendMetricCodesJson;
    }

    public void setTrendMetricCodesJson(String trendMetricCodesJson) {
        this.trendMetricCodesJson = trendMetricCodesJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
