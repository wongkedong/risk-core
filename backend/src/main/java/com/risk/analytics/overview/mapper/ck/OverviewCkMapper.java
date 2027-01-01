package com.risk.analytics.overview.mapper.ck;

import com.risk.analytics.overview.dto.ValSummaryRow;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览 ClickHouse 只读 Mapper（dwd_val_summary 白名单列）。
 */
public interface OverviewCkMapper {

    ValSummaryRow selectSummary(@Param("portId") String portId, @Param("bizDate") LocalDate bizDate);

    List<ValSummaryRow> selectValSeries(@Param("portId") String portId,
                                        @Param("startDate") LocalDate startDate,
                                        @Param("endDate") LocalDate endDate);
}
