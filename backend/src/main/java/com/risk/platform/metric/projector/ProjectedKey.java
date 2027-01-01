package com.risk.platform.metric.projector;

import java.time.LocalDate;

/**
 * 强类型投影行键：组合代码 + 业务日期。
 */
public record ProjectedKey(String portId, LocalDate bizDate) {
}
