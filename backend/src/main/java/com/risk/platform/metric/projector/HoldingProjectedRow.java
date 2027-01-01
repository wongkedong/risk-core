package com.risk.platform.metric.projector;

import com.risk.platform.metric.dto.MetricValueItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓事实表（vw_tag_val_pt_detail）强类型投影行。
 */
public record HoldingProjectedRow(
        String portId,
        LocalDate bizDate,
        String secId,
        String secName,
        String planAstName,
        String accountClassType,
        String penetrateType,
        List<MetricValueItem> items
) {
}
