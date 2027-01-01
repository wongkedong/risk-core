package com.risk.analytics.overview.mapper.ck;

import com.risk.analytics.overview.dto.NavPointDto;
import com.risk.analytics.overview.dto.OverviewSummaryDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览 ClickHouse 只读 Mapper（dwd_val_summary）。
 */
public interface OverviewCkMapper {

    OverviewSummaryDto findSummary(@Param("portId") String portId, @Param("bizDate") LocalDate bizDate);

    List<NavPointDto> findNavSeries(@Param("portId") String portId,
                                    @Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);
}
