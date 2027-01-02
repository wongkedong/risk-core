package com.risk.platform.metric.dto;

/**
 * CK 物理列探查 DTO：system.columns 列名、类型、注释与"是否已注册为指标"标记。
 */
public record CkColumnInfoDto(
        String columnName,
        String dataType,
        String comment,
        boolean registered
) {

    public CkColumnInfoDto withRegistered(boolean registeredFlag) {
        return new CkColumnInfoDto(columnName, dataType, comment, registeredFlag);
    }
}
