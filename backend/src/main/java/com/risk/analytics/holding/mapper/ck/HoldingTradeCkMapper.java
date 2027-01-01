package com.risk.analytics.holding.mapper.ck;

import com.risk.analytics.holding.dto.HoldingChangeTradeRowDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 持仓变动下钻专用只读 ClickHouse Mapper（dwd_trn_trade 直投交易 + 持仓会计分类取数）。
 */
public interface HoldingTradeCkMapper {

    List<String> findDistinctTradeSecIds(@Param("portIds") List<String> portIds,
                                         @Param("startDate") LocalDate startDate,
                                         @Param("endDate") LocalDate endDate);

    List<String> findHoldingSecIdsByAccountClass(@Param("portIds") List<String> portIds,
                                                 @Param("startDate") LocalDate startDate,
                                                 @Param("endDate") LocalDate endDate,
                                                 @Param("category") String category,
                                                 @Param("unclassified") boolean unclassified);

    long countTradesBySecIds(@Param("portIds") List<String> portIds,
                             @Param("startDate") LocalDate startDate,
                             @Param("endDate") LocalDate endDate,
                             @Param("secIds") List<String> secIds);

    List<HoldingChangeTradeRowDto> findTradesBySecIds(@Param("portIds") List<String> portIds,
                                                      @Param("startDate") LocalDate startDate,
                                                      @Param("endDate") LocalDate endDate,
                                                      @Param("secIds") List<String> secIds,
                                                      @Param("limit") int limit,
                                                      @Param("offset") long offset);

    long countTradesByCurrency(@Param("portIds") List<String> portIds,
                               @Param("startDate") LocalDate startDate,
                               @Param("endDate") LocalDate endDate,
                               @Param("currency") String currency,
                               @Param("unclassified") boolean unclassified);

    List<HoldingChangeTradeRowDto> findTradesByCurrency(@Param("portIds") List<String> portIds,
                                                        @Param("startDate") LocalDate startDate,
                                                        @Param("endDate") LocalDate endDate,
                                                        @Param("currency") String currency,
                                                        @Param("unclassified") boolean unclassified,
                                                        @Param("limit") int limit,
                                                        @Param("offset") long offset);
}
