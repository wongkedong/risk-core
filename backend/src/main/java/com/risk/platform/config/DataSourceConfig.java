package com.risk.platform.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;

/**
 * 基础数据源模板装配：仅暴露只读 ClickHouse NamedParameterJdbcTemplate Bean。
 * 该 Bean 仅允许 com.risk.platform.metric.projector.CkMetricProjector 注入使用。
 */
@Configuration
public class DataSourceConfig {

    @Bean(name = "ckNamedParameterJdbcTemplate")
    public NamedParameterJdbcTemplate ckNamedParameterJdbcTemplate(
            @Qualifier("ckDs") DataSource ckDs) {
        return new NamedParameterJdbcTemplate(ckDs);
    }
}
