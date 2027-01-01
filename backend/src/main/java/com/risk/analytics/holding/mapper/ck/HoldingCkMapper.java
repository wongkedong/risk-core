package com.risk.analytics.holding.mapper.ck;

import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.HoldingNetAssetDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓分析 ClickHouse 只读 Mapper（vw_tag_val_pt_detail / dwd_val_summary）。
 */
public interface HoldingCkMapper {

    List<HoldingItemDto> findHoldings(@Param("portIds") List<String> portIds,
                                      @Param("bizDate") LocalDate bizDate,
                                      @Param("penetrateTypes") List<String> penetrateTypes);

    List<HoldingNetAssetDto> findNetAssets(@Param("portIds") List<String> portIds,
                                           @Param("bizDate") LocalDate bizDate);
}
