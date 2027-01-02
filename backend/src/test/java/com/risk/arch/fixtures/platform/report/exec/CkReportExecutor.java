package com.risk.arch.fixtures.platform.report.exec;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * ARCH-08 白名单正向夹具：受控台账执行器允许依赖 NamedParameterJdbcTemplate。
 */
public class CkReportExecutor {

    private final NamedParameterJdbcTemplate template;

    public CkReportExecutor(NamedParameterJdbcTemplate template) {
        this.template = template;
    }

    public NamedParameterJdbcTemplate template() {
        return template;
    }
}
