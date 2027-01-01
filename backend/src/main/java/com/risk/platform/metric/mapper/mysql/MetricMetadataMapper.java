package com.risk.platform.metric.mapper.mysql;

import com.risk.platform.metric.entity.MetaMetricEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MySQL 指标元数据只读 Mapper（模块无关白名单）。
 */
public interface MetricMetadataMapper {

    List<MetaMetricEntity> findEnabledByModule(@Param("moduleKey") String moduleKey);

    List<MetaMetricEntity> findAllEnabled();
}
