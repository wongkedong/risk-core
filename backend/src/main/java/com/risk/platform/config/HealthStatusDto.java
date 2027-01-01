package com.risk.platform.config;

/**
 * GET /api/health 强类型响应体：整体状态 + 双数据源连通性摘要。
 */
public record HealthStatusDto(String status, ComponentHealth mysql, ComponentHealth clickhouse) {

    public record ComponentHealth(String status, String error) {
    }
}
