package com.risk.platform.report.exec;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.exec.TabularDtos.ReportFilterParam;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 受控台账 SQL 分页/统计包装与筛选参数白名单绑定辅助（不直接依赖 JdbcTemplate）。
 */
final class ReportSqlSupport {

    private static final Pattern TRAILING_LIMIT = Pattern.compile(
            "(?is)\\s+LIMIT\\s+\\d+(?:\\s*,\\s*\\d+|\\s+OFFSET\\s+\\d+)?\\s*$");
    private static final Set<String> RESERVED_KEYS = Set.of(
            "portids", "asofdate", "startdate", "enddate", "__limit", "__offset");

    private ReportSqlSupport() {
    }

    static String stripTrailingLimit(String sqlTemplate) {
        String trimmed = sqlTemplate.trim();
        return TRAILING_LIMIT.matcher(trimmed).replaceFirst("").trim();
    }

    static String buildPageSql(String baseSql) {
        return baseSql + " LIMIT :__limit OFFSET :__offset";
    }

    static String buildCountSql(String baseSql) {
        return "SELECT count() FROM (" + baseSql + ") AS report_sub";
    }

    static void bindFilters(List<ReportFilterDef> configured, List<ReportFilterParam> requested,
                            MapSqlParameterSource params) {
        Map<String, String> supplied = new HashMap<>();
        if (requested != null) {
            for (ReportFilterParam param : requested) {
                if (param == null || param.filterKey() == null || param.filterKey().isBlank()) {
                    continue;
                }
                supplied.put(param.filterKey().trim(), param.value());
            }
        }
        Set<String> allowed = new HashSet<>();
        if (configured != null) {
            for (ReportFilterDef def : configured) {
                if (def == null || def.filterKey() == null || def.filterKey().isBlank()) {
                    continue;
                }
                String key = def.filterKey().trim();
                String normalized = key.toLowerCase(Locale.ROOT);
                if (RESERVED_KEYS.contains(normalized)) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "筛选标识与系统占位符冲突: " + key);
                }
                allowed.add(key);
                String value = supplied.containsKey(key) ? supplied.get(key) : def.defaultValue();
                String text = value == null ? "" : value.trim();
                if (Boolean.TRUE.equals(def.required()) && text.isEmpty()) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "筛选条件不能为空: " + (def.label() == null ? key : def.label()));
                }
                params.addValue(key, text);
            }
        }
        for (String key : supplied.keySet()) {
            if (!allowed.contains(key)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "不支持的筛选条件: " + key);
            }
        }
    }
}
