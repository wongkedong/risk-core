package com.risk.analytics.trade.mapper.ck;

import com.risk.analytics.trade.dto.TradeItemDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 交易分析 ClickHouse 只读 Mapper（dwd_trn_trade）。
 */
public interface TradeCkMapper {

    List<TradeItemDto> findTrades(@Param("portId") String portId,
                                  @Param("startDate") LocalDate startDate,
                                  @Param("endDate") LocalDate endDate,
                                  @Param("limit") int limit,
                                  @Param("offset") long offset);

    long countTrades(@Param("portId") String portId,
                     @Param("startDate") LocalDate startDate,
                     @Param("endDate") LocalDate endDate);
}
