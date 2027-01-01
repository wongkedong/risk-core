package com.risk.platform.metric.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新建/更新个人指标模板入参。
 */
public class SaveMetricTemplateRequest {

    @NotBlank(message = "moduleKey 不能为空")
    private String moduleKey;

    @NotBlank(message = "templateName 不能为空")
    @Size(max = 64, message = "模板名称不能超过 64 字符")
    private String templateName;

    @NotEmpty(message = "metricCodes 至少选择 1 个指标")
    private List<String> metricCodes;

    private List<String> trendMetricCodes;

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
}
