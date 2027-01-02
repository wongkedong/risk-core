package com.risk.platform.dict.dto;

import java.util.List;

/**
 * 强类型字典分组 DTO：按 dictType 分组的启用字典项集合。
 */
public class DictGroupDto {

    private String dictType;
    private List<DictItemDto> items;

    public DictGroupDto() {
    }

    public DictGroupDto(String dictType, List<DictItemDto> items) {
        this.dictType = dictType;
        this.items = items;
    }

    public String getDictType() {
        return dictType;
    }

    public void setDictType(String dictType) {
        this.dictType = dictType;
    }

    public List<DictItemDto> getItems() {
        return items;
    }

    public void setItems(List<DictItemDto> items) {
        this.items = items;
    }
}
