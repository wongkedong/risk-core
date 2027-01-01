package com.risk.analytics.holding.mapper.ck;

import com.risk.analytics.holding.dto.HoldingItemDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓分析 ClickHouse 只读 Mapper（vw_tag_val_pt_detail）。
 */
public interface HoldingCkMapper {

    List<String> findPenetrateTypes(@Param("portId") String portId, @Param("bizDate") LocalDate bizDate);

    List<HoldingItemDto> findHoldings(@Param("portId") String portId,
                                      @Param("bizDate") LocalDate bizDate,
                                      @Param("penetrateType") String penetrateType);
}
