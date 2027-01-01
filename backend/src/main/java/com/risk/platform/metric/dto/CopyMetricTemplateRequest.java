package com.risk.platform.metric.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 另存为模板副本入参。
 */
public class CopyMetricTemplateRequest {

    @NotBlank(message = "templateName 不能为空")
    @Size(max = 64, message = "模板名称不能超过 64 字符")
    private String templateName;

    public String getTemplateName() {
        return templateName;
    }

    public void setTemplateName(String templateName) {
        this.templateName = templateName;
    }
}
