package com.risk.arch.fixtures.platform.config;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * ARCH-08 负向夹具：非白名单类不得依赖 JdbcTemplate。
 */
public class BadJdbcTemplateUser {

    private final JdbcTemplate jdbcTemplate;

    public BadJdbcTemplateUser(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public JdbcTemplate template() {
        return jdbcTemplate;
    }
}
