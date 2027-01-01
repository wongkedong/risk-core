package com.risk.platform.metric.mapper.mysql;

import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MySQL 用户模板与个人默认映射读写 Mapper。
 */
public interface MetricTemplateMapper {

    List<UserMetricTemplateEntity> findVisibleTemplates(@Param("moduleKey") String moduleKey,
                                                        @Param("userId") Long userId);

    UserMetricTemplateEntity findById(@Param("id") Long id);

    Long findDefaultTemplateId(@Param("userId") Long userId, @Param("moduleKey") String moduleKey);

    int insertTemplate(UserMetricTemplateEntity entity);

    int updateTemplate(UserMetricTemplateEntity entity);

    int deleteTemplate(@Param("id") Long id);

    int upsertDefault(@Param("userId") Long userId, @Param("moduleKey") String moduleKey,
                      @Param("templateId") Long templateId);

    int deleteDefaultByTemplateId(@Param("templateId") Long templateId);
}
