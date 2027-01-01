package com.risk.analytics.overview.mapper.ck;

import com.risk.analytics.overview.dto.ValSummaryRow;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 产品总览 ClickHouse 只读 Mapper（dwd_val_summary 白名单列，禁 JOIN/FINAL）。
 */
public interface OverviewCkMapper {

    long countValRecords(@Param("portIds") List<String> portIds,
                         @Param("startDate") LocalDate startDate,
                         @Param("endDate") LocalDate endDate);

    List<ValSummaryRow> selectValRecordsPage(@Param("portIds") List<String> portIds,
                                             @Param("startDate") LocalDate startDate,
                                             @Param("endDate") LocalDate endDate,
                                             @Param("size") int size,
                                             @Param("offset") long offset);

    List<ValSummaryRow> selectValSeriesBatch(@Param("portIds") List<String> portIds,
                                             @Param("startDate") LocalDate startDate,
                                             @Param("endDate") LocalDate endDate);
}
