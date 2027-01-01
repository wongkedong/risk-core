package com.risk.platform.meta.mapper.ck;

import com.risk.platform.meta.dto.PortfolioItemDto;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * ClickHouse 组合主数据只读 Mapper（dwd_ptl_info）。
 */
public interface PortfolioMetaCkMapper {

    List<PortfolioItemDto> findValidPortfolios(@Param("platformDate") LocalDate platformDate);
}
