package com.risk.platform.metric.mapper.mysql;

import com.risk.platform.metric.dto.MetricModuleAssignmentDto;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 管理端 MySQL 写 Mapper：指标、meta_module_metric 模块分配与 SYSTEM 预置模板管理。
 */
public interface MetricAdminMapper {

    List<MetaMetricEntity> listAllMetrics();

    MetaMetricEntity findByCode(@Param("metricCode") String metricCode);

    int insertMetric(MetaMetricEntity entity);

    int updateMetric(MetaMetricEntity entity);

    int deleteMetric(@Param("metricCode") String metricCode);

    List<MetricModuleAssignmentDto> listModuleAssignments();

    List<String> findModuleKeysByMetricCode(@Param("metricCode") String metricCode);

    int insertModuleAssignment(@Param("moduleKey") String moduleKey,
                               @Param("metricCode") String metricCode);

    int deleteModuleAssignments(@Param("metricCode") String metricCode);

    long countSystemTemplateUsage(@Param("metricCode") String metricCode);

    List<String> listRegisteredColumns(@Param("tableName") String tableName);

    List<UserMetricTemplateEntity> findSystemTemplates(@Param("moduleKey") String moduleKey);

    long countSystemTemplates(@Param("moduleKey") String moduleKey);

    long countSystemDefaults(@Param("moduleKey") String moduleKey,
                             @Param("excludeId") Long excludeId);

    int updateSystemTemplate(UserMetricTemplateEntity entity);

    int setSystemDefaultExclusive(@Param("moduleKey") String moduleKey,
                                  @Param("keepId") Long keepId);
}
