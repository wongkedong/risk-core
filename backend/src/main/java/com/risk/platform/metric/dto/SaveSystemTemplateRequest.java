package com.risk.platform.metric.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * SYSTEM 预置模板新增/编辑强类型入参。
 */
public class SaveSystemTemplateRequest {

    @NotBlank(message = "moduleKey 不能为空")
    @Size(max = 32, message = "moduleKey 长度不能超过 32")
    private String moduleKey;

    @NotBlank(message = "templateName 不能为空")
    @Size(max = 64, message = "templateName 长度必须在 64 字符以内")
    private String templateName;

    private List<String> metricCodes;

    private List<String> trendMetricCodes;

    @Min(value = 0, message = "isSystemDefault 仅允许 0 或 1")
    @Max(value = 1, message = "isSystemDefault 仅允许 0 或 1")
    private Integer isSystemDefault;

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

    public List<String> getMetricCodes() {
        return metricCodes;
    }

    public void setMetricCodes(List<String> metricCodes) {
        this.metricCodes = metricCodes;
    }

    public List<String> getTrendMetricCodes() {
        return trendMetricCodes;
    }

    public void setTrendMetricCodes(List<String> trendMetricCodes) {
        this.trendMetricCodes = trendMetricCodes;
    }

    public Integer getIsSystemDefault() {
        return isSystemDefault;
    }

    public void setIsSystemDefault(Integer isSystemDefault) {
        this.isSystemDefault = isSystemDefault;
    }
}
