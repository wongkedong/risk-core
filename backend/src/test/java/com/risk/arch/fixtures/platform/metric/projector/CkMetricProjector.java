package com.risk.arch.fixtures.platform.metric.projector;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * ARCH-08 正向夹具：白名单类允许依赖 NamedParameterJdbcTemplate。
 */
public class CkMetricProjector {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public CkMetricProjector(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public NamedParameterJdbcTemplate template() {
        return jdbcTemplate;
    }
}
