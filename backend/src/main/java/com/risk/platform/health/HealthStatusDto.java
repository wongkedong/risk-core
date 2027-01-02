package com.risk.platform.health;

import java.time.Instant;

/**
 * GET /api/health 强类型响应体：整体状态 + 双数据源连通性 + 探测时间戳。
 * 严禁携带异常堆栈、SQL 详情或数据库连接串等敏感信息。
 */
public record HealthStatusDto(String status, String mysql, String clickhouse, Instant timestamp) {
}
