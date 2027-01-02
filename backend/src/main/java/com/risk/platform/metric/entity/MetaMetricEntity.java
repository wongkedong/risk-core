package com.risk.platform.metric.entity;

/**
 * meta_metric 与 meta_module_metric 联合查询行实体。
 */
public class MetaMetricEntity {

    private String metricCode;
    private String metricName;
    private String categoryCode;
    private String categoryName;
    private String sourceGroup;
    private String metricKind;
    private String sourceTable;
    private String sourceColumn;
    private String valueType;
    private String entityGrain;
    private String dictType;
    private String formatType;
    private Integer decimalPlaces;
    private String unit;
    private Integer trendCapable;
    private String description;
    private Integer status;
    private Integer defaultVisible;
    private Integer defaultTrend;
    private Integer sortOrder;
    private Integer enabled;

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

    public Integer getDefaultVisible() {
        return defaultVisible;
    }

    public void setDefaultVisible(Integer defaultVisible) {
        this.defaultVisible = defaultVisible;
    }

    public Integer getDefaultTrend() {
        return defaultTrend;
    }

    public void setDefaultTrend(Integer defaultTrend) {
        this.defaultTrend = defaultTrend;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getEnabled() {
        return enabled;
    }

    public void setEnabled(Integer enabled) {
        this.enabled = enabled;
    }
}
