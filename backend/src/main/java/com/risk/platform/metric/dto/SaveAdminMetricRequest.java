package com.risk.platform.metric.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 指标新增/编辑强类型入参：sourceTable/sourceColumn 与 moduleKeys 在服务层做强校验。
 */
public class SaveAdminMetricRequest {

    @NotBlank(message = "metricCode 不能为空")
    @Size(max = 64, message = "metricCode 长度不能超过 64")
    @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "metricCode 仅允许小写字母开头的字母数字下划线")
    private String metricCode;

    @NotBlank(message = "metricName 不能为空")
    @Size(max = 64, message = "metricName 长度不能超过 64")
    private String metricName;

    @NotBlank(message = "categoryCode 不能为空")
    @Size(max = 32, message = "categoryCode 长度不能超过 32")
    private String categoryCode;

    @NotBlank(message = "categoryName 不能为空")
    @Size(max = 64, message = "categoryName 长度不能超过 64")
    private String categoryName;

    @NotBlank(message = "sourceGroup 不能为空")
    @Size(max = 32, message = "sourceGroup 长度不能超过 32")
    private String sourceGroup;

    @Pattern(regexp = "DIRECT_COLUMN|COMPUTED", message = "metricKind 仅允许 DIRECT_COLUMN 或 COMPUTED")
    private String metricKind;

    @Size(max = 64, message = "sourceTable 长度不能超过 64")
    private String sourceTable;

    @Size(max = 64, message = "sourceColumn 长度不能超过 64")
    private String sourceColumn;

    @Pattern(regexp = "DECIMAL|TEXT|DATE", message = "valueType 仅允许 DECIMAL/TEXT/DATE")
    private String valueType;

    @Pattern(regexp = "PORTFOLIO|HOLDING|ASSET|TRADE", message = "entityGrain 非法")
    private String entityGrain;

    @Size(max = 64, message = "dictType 长度不能超过 64")
    private String dictType;

    @NotBlank(message = "formatType 不能为空")
    @Size(max = 16, message = "formatType 长度不能超过 16")
    private String formatType;

    @Min(value = 0, message = "decimalPlaces 不能为负数")
    @Max(value = 8, message = "decimalPlaces 不能超过 8")
    private Integer decimalPlaces;

    @Size(max = 16, message = "unit 长度不能超过 16")
    private String unit;

    @Min(value = 0, message = "trendCapable 仅允许 0 或 1")
    @Max(value = 1, message = "trendCapable 仅允许 0 或 1")
    private Integer trendCapable;

    @Size(max = 256, message = "description 长度不能超过 256")
    private String description;

    @Min(value = 0, message = "status 仅允许 0 或 1")
    @Max(value = 1, message = "status 仅允许 0 或 1")
    private Integer status;

    private List<String> moduleKeys;

    public String getMetricCode() {
        return metricCode;
    }

    public void setMetricCode(String metricCode) {
        this.metricCode = metricCode;
    }

    public String getMetricName() {
        return metricName;
    }

    public void setMetricName(String metricName) {
        this.metricName = metricName;
    }

    public String getCategoryCode() {
        return categoryCode;
    }

    public void setCategoryCode(String categoryCode) {
        this.categoryCode = categoryCode;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getSourceGroup() {
        return sourceGroup;
    }

    public void setSourceGroup(String sourceGroup) {
        this.sourceGroup = sourceGroup;
    }

    public String getMetricKind() {
        return metricKind;
    }

    public void setMetricKind(String metricKind) {
        this.metricKind = metricKind;
    }

    public String getSourceTable() {
        return sourceTable;
    }

    public void setSourceTable(String sourceTable) {
        this.sourceTable = sourceTable;
    }

    public String getSourceColumn() {
        return sourceColumn;
    }

    public void setSourceColumn(String sourceColumn) {
        this.sourceColumn = sourceColumn;
    }

    public String getValueType() {
        return valueType;
    }

    public void setValueType(String valueType) {
        this.valueType = valueType;
    }

    public String getEntityGrain() {
        return entityGrain;
    }

    public void setEntityGrain(String entityGrain) {
        this.entityGrain = entityGrain;
    }

    public String getDictType() {
        return dictType;
    }

    public void setDictType(String dictType) {
        this.dictType = dictType;
    }

    public String getFormatType() {
        return formatType;
    }

    public void setFormatType(String formatType) {
        this.formatType = formatType;
    }

    public Integer getDecimalPlaces() {
        return decimalPlaces;
    }

    public void setDecimalPlaces(Integer decimalPlaces) {
        this.decimalPlaces = decimalPlaces;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public Integer getTrendCapable() {
        return trendCapable;
    }

    public void setTrendCapable(Integer trendCapable) {
        this.trendCapable = trendCapable;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public List<String> getModuleKeys() {
        return moduleKeys;
    }

    public void setModuleKeys(List<String> moduleKeys) {
        this.moduleKeys = moduleKeys;
    }
}
