package com.risk.platform.metric.dto;

/**
 * meta_module_metric 模块分配行 DTO。
 * 注意：MyBatis resultMap 需要通过 setter 注入，严禁定义为 record。
 */
public class MetricModuleAssignmentDto {

    private String moduleKey;
    private String metricCode;

    public String getModuleKey() {
        return moduleKey;
    }

    public void setModuleKey(String moduleKey) {
        this.moduleKey = moduleKey;
    }

    public String getMetricCode() {
        return metricCode;
    }

    public void setMetricCode(String metricCode) {
        this.metricCode = metricCode;
    }
}
