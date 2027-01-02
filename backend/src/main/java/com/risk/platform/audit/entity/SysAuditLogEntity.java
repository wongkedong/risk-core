package com.risk.platform.audit.entity;

import java.time.LocalDateTime;

/**
 * sys_audit_log 表实体：记录操作人、分类、动作、脱敏摘要、耗时、慢标记与结果。
 */
public class SysAuditLogEntity {

    private Long id;
    private String username;
    private String category;
    private String action;
    private String paramsSummary;
    private Long durationMs;
    private Boolean isSlow;
    private String status;
    private String errorSummary;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getParamsSummary() {
        return paramsSummary;
    }

    public void setParamsSummary(String paramsSummary) {
        this.paramsSummary = paramsSummary;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Long durationMs) {
        this.durationMs = durationMs;
    }

    public Boolean getIsSlow() {
        return isSlow;
    }

    public void setIsSlow(Boolean isSlow) {
        this.isSlow = isSlow;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getErrorSummary() {
        return errorSummary;
    }

    public void setErrorSummary(String errorSummary) {
        this.errorSummary = errorSummary;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
