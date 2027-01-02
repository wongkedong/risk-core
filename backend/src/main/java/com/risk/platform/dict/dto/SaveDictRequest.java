package com.risk.platform.dict.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新增/修改字典项入参校验 DTO。
 */
public class SaveDictRequest {

    @NotBlank(message = "字典类型不能为空")
    @Size(max = 64, message = "字典类型长度不能超过 64")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "字典类型仅允许字母数字与下划线")
    private String dictType;

    @NotBlank(message = "字典编码不能为空")
    @Size(max = 64, message = "字典编码长度不能超过 64")
    private String dictCode;

    @NotBlank(message = "字典名称不能为空")
    @Size(max = 128, message = "字典名称长度不能超过 128")
    private String dictLabel;

    @Min(value = 0, message = "排序值不能为负数")
    @Max(value = 9999, message = "排序值不能超过 9999")
    private Integer sortOrder;

    @Min(value = 0, message = "enabled 仅允许 0 或 1")
    @Max(value = 1, message = "enabled 仅允许 0 或 1")
    private Integer enabled;

    @Size(max = 256, message = "备注长度不能超过 256")
    private String remark;

    public String getDictType() {
        return dictType;
    }

    public void setDictType(String dictType) {
        this.dictType = dictType;
    }

    public String getDictCode() {
        return dictCode;
    }

    public void setDictCode(String dictCode) {
        this.dictCode = dictCode;
    }

    public String getDictLabel() {
        return dictLabel;
    }

    public void setDictLabel(String dictLabel) {
        this.dictLabel = dictLabel;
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

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
