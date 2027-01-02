package com.risk.platform.report.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.ck.CkSlowQueryLogger;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.report.dto.ReportConfigModels.DryRunResultDto;
import com.risk.platform.report.dto.ReportConfigModels.DryRunRow;
import com.risk.platform.report.dto.ReportConfigModels.InferredColumnDto;
import com.risk.platform.report.dto.ReportDateMode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 台账试运行执行器：仅使用 1 个测试组合 + 1 天日期 + LIMIT 5，从 ResultSetMetaData 推演输出列。
 */
@Component
public class ReportDryRunExecutor {

    static final String TEST_PORT_ID = "0000000";
    private static final int PREVIEW_LIMIT = 5;
    private static final int QUERY_TIMEOUT_SECONDS = 15;

    private final DataSource ckDataSource;
    private final MetaService metaService;

    public ReportDryRunExecutor(@Qualifier("ckDs") DataSource ckDataSource,
                                MetaService metaService) {
        this.ckDataSource = ckDataSource;
        this.metaService = metaService;
    }

    public DryRunResultDto execute(String sqlTemplate, ReportDateMode dateMode) {
        if (dateMode == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期模式不能为空");
        }
        LocalDate platformDate = metaService.getSystemContext().getPlatformDate();
        if (platformDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "平台日未配置，无法执行试运行");
        }
        Map<String, String> params = new HashMap<>();
        params.put("portIds", TEST_PORT_ID);
        String dateText = platformDate.toString();
        if (dateMode == ReportDateMode.AS_OF_DATE) {
            params.put("asOfDate", dateText);
        } else {
            params.put("startDate", dateText);
            params.put("endDate", dateText);
        }
        BoundQuery bound = bind(applyPreviewLimit(sqlTemplate), params);
        long startNanos = System.nanoTime();
        try {
            return executeQuery(bound);
        } finally {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            CkSlowQueryLogger.logIfSlow("ReportDryRunExecutor.dryRun", elapsedMs);
        }
    }

    private DryRunResultDto executeQuery(BoundQuery bound) {
        try (Connection connection = ckDataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(bound.sql())) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            for (int i = 0; i < bound.values().size(); i++) {
                statement.setString(i + 1, bound.values().get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                List<InferredColumnDto> columns = readColumns(resultSet.getMetaData());
                List<DryRunRow> rows = new ArrayList<>();
                while (rows.size() < PREVIEW_LIMIT && resultSet.next()) {
                    List<String> cells = new ArrayList<>(columns.size());
                    for (int i = 1; i <= columns.size(); i++) {
                        cells.add(formatCell(resultSet.getObject(i)));
                    }
                    rows.add(new DryRunRow(List.copyOf(cells)));
                }
                return new DryRunResultDto(List.copyOf(columns), List.copyOf(rows));
            }
        } catch (SQLTimeoutException ex) {
            throw new BizException(ErrorCode.QUERY_TIMEOUT, "试运行查询超时，请简化 SQL 或缩小查询范围");
        } catch (SQLException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "试运行执行失败: " + ex.getMessage());
        }
    }

    private List<InferredColumnDto> readColumns(ResultSetMetaData metaData) throws SQLException {
        int count = metaData.getColumnCount();
        List<InferredColumnDto> columns = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            String columnKey = metaData.getColumnLabel(i);
            if (columnKey == null || columnKey.isBlank()) {
                columnKey = metaData.getColumnName(i);
            }
            String sqlType = metaData.getColumnTypeName(i);
            boolean nullable = metaData.isNullable(i) != ResultSetMetaData.columnNoNulls
                    || (sqlType != null && sqlType.toUpperCase(Locale.ROOT).contains("NULLABLE"));
            columns.add(new InferredColumnDto(columnKey, sqlType, inferFormatType(sqlType),
                    nullable, precision(metaData, i), scale(metaData, i)));
        }
        return columns;
    }

    private int precision(ResultSetMetaData metaData, int index) {
        try {
            return metaData.getPrecision(index);
        } catch (SQLException ex) {
            return 0;
        }
    }

    private int scale(ResultSetMetaData metaData, int index) {
        try {
            return metaData.getScale(index);
        } catch (SQLException ex) {
            return 0;
        }
    }

    private String inferFormatType(String sqlType) {
        String upper = sqlType == null ? "" : sqlType.toUpperCase(Locale.ROOT);
        if (upper.contains("DATE") || upper.contains("TIME")) {
            return "DATE";
        }
        if (upper.contains("INT") || upper.contains("DECIMAL") || upper.contains("FLOAT")
                || upper.contains("NUMERIC")) {
            return "NUMBER";
        }
        return "TEXT";
    }

    private String formatCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toString();
        }
        if (value instanceof LocalDate date) {
            return date.toString();
        }
        return String.valueOf(value);
    }

    private String applyPreviewLimit(String sqlTemplate) {
        String trimmed = sqlTemplate.trim();
        String withLimit = trimmed.replaceFirst(
                "(?is)\\s+LIMIT\\s+\\d+(?:\\s+OFFSET\\s+\\d+)?\\s*$", " LIMIT " + PREVIEW_LIMIT);
        if (!withLimit.equals(trimmed)) {
            return withLimit;
        }
        if (trimmed.matches("(?is).*\\bLIMIT\\s+\\d+\\s*$")) {
            return trimmed;
        }
        return trimmed + " LIMIT " + PREVIEW_LIMIT;
    }

    private BoundQuery bind(String sqlTemplate, Map<String, String> params) {
        StringBuilder sql = new StringBuilder(sqlTemplate.length());
        List<String> values = new ArrayList<>();
        int i = 0;
        while (i < sqlTemplate.length()) {
            char ch = sqlTemplate.charAt(i);
            boolean startsPlaceholder = ch == ':'
                    && i + 1 < sqlTemplate.length()
                    && (i == 0 || sqlTemplate.charAt(i - 1) != ':')
                    && Character.isLetter(sqlTemplate.charAt(i + 1));
            if (!startsPlaceholder) {
                sql.append(ch);
                i++;
                continue;
            }
            int end = i + 1;
            while (end < sqlTemplate.length() && isPlaceholderChar(sqlTemplate.charAt(end))) {
                end++;
            }
            String name = sqlTemplate.substring(i + 1, end);
            sql.append('?');
            values.add(params.getOrDefault(name, ""));
            i = end;
        }
        return new BoundQuery(sql.toString(), values);
    }

    private boolean isPlaceholderChar(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_';
    }

    private record BoundQuery(String sql, List<String> values) {
    }
}
