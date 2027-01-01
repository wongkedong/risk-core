package com.risk.analytics.trade.mapper.ck;

import com.risk.analytics.trade.dto.TradeAggRowDto;
import com.risk.analytics.trade.dto.TradeDailyAggDto;
import com.risk.analytics.trade.dto.TradeKpiDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 交易分析 ClickHouse 只读聚合 Mapper（dwd_trn_trade，多组合白名单统计查询）。
 * 全部查询恒定携带 6 项固定过滤：PORT_ID 白名单、日期闭区间、_sign = 1、
 * TRAN_SIDE LIKE 'T%'、SEC_ID 非空、恒定排除已撤销记录。
 */
public interface TradeCkMapper {

    /** 总 KPI：笔数、SUM(LONG_AMOUNT)、SUM(LONG_TRAN_FEE + TRAN_COMMISION)、涉及证券数。 */
    TradeKpiDto sumTradeKpis(@Param("portIds") List<String> portIds,
                             @Param("startDate") LocalDate startDate,
                             @Param("endDate") LocalDate endDate);

    /** 按日成交走势聚合：TRAN_DATE 升序。 */
    List<TradeDailyAggDto> sumTradesDaily(@Param("portIds") List<String> portIds,
                                          @Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate);

    /** 按交易方向聚合（单表，零 dwd_ast_info 查询）。 */
    List<TradeAggRowDto> sumTradesByTranSide(@Param("portIds") List<String> portIds,
                                             @Param("startDate") LocalDate startDate,
                                             @Param("endDate") LocalDate endDate);

    /** 按交易场所聚合（单表）。 */
    List<TradeAggRowDto> sumTradesByTradeMarket(@Param("portIds") List<String> portIds,
                                                @Param("startDate") LocalDate startDate,
                                                @Param("endDate") LocalDate endDate);

    /** 按交易对手聚合（单表）。 */
    List<TradeAggRowDto> sumTradesByCounterParty(@Param("portIds") List<String> portIds,
                                                 @Param("startDate") LocalDate startDate,
                                                 @Param("endDate") LocalDate endDate);

    /** 按证券聚合：SEC_TYPE / INDUSTRY_SW 维度先按 SEC_ID 聚合，再内存反查分类归并。 */
    List<TradeAggRowDto> sumTradesBySecId(@Param("portIds") List<String> portIds,
                                          @Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate);
}
