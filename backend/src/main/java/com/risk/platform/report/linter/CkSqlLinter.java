package com.risk.platform.report.linter;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.projector.RegisteredCkTable;
import com.risk.platform.report.dto.ReportDateMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 台账受控 SQL 静态安全审计器：仅允许单条 SELECT 且 FROM 目标表必须命中 RegisteredCkTable 白名单。
 */
public final class CkSqlLinter {

    private static final Pattern FORBIDDEN_WRITE_KEYWORDS = Pattern.compile(
            "(?i)\\b(?:INSERT|UPDATE|DELETE|DROP|ALTER|CREATE|TRUNCATE|RENAME|ATTACH|DETACH"
                    + "|OPTIMIZE|GRANT|REVOKE|KILL|SYSTEM|USE|CALL|EXECUTE|MERGE|COPY)\\b");
    private static final Pattern FINAL_KEYWORD = Pattern.compile("(?i)\\bFINAL\\b");
    private static final Pattern JOIN_KEYWORD = Pattern.compile("(?i)\\bJOIN\\b");
    private static final Pattern SELECT_STAR = Pattern.compile(
            "(?i)\\bSELECT\\s+(?:DISTINCT\\s+)?(?:[A-Za-z_][A-Za-z0-9_]*\\s*\\.\\s*)?\\*"
                    + "|,\\s*(?:[A-Za-z_][A-Za-z0-9_]*\\s*\\.\\s*)?\\*(?=\\s*(?:,|\\bFROM\\b|$))");
    private static final Pattern FROM_CLAUSE = Pattern.compile(
            "(?i)\\bFROM\\s+([A-Za-z_`][A-Za-z0-9_`.$]*)");
    private static final Pattern FROM_SUBQUERY = Pattern.compile("(?i)\\bFROM\\s*\\(");
    private static final Pattern PORT_IDS = Pattern.compile(":portIds\\b");
    private static final Pattern AS_OF_DATE = Pattern.compile(":asOfDate\\b");
    private static final Pattern START_DATE = Pattern.compile(":startDate\\b");
    private static final Pattern END_DATE = Pattern.compile(":endDate\\b");

    private CkSqlLinter() {
    }

    /** 校验失败直接抛出 BAD_REQUEST（中文原因），通过则静默返回。 */
    public static void assertValid(String sqlTemplate, ReportDateMode dateMode) {
        List<String> errors = lint(sqlTemplate, dateMode);
        if (!errors.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, errors.get(0));
        }
    }

    /** 返回全部违规原因；空列表表示通过。 */
    public static List<String> lint(String sqlTemplate, ReportDateMode dateMode) {
        List<String> errors = new ArrayList<>();
        if (sqlTemplate == null || sqlTemplate.isBlank()) {
            errors.add("SQL 模板不能为空");
            return errors;
        }
        if (dateMode == null) {
            errors.add("日期模式不能为空");
            return errors;
        }
        boolean[] unterminated = {false};
        String cleaned = stripStringLiterals(sqlTemplate, unterminated);
        if (unterminated[0]) {
            errors.add("SQL 字符串字面量未闭合");
        }
        if (containsComment(cleaned)) {
            errors.add("SQL 模板禁止包含注释");
        }
        if (cleaned.indexOf(';') >= 0) {
            errors.add("SQL 仅允许单条 SELECT 语句，禁止分号多语句");
        }
        String normalized = cleaned.replaceAll("\\s+", " ").trim();
        if (!startsWithSelect(normalized)) {
            errors.add("SQL 仅允许单条 SELECT 查询语句");
        }
        Matcher writeMatcher = FORBIDDEN_WRITE_KEYWORDS.matcher(normalized);
        if (writeMatcher.find()) {
            errors.add("SQL 模板禁止包含写入或 DDL 关键字: " + writeMatcher.group());
        }
        if (FINAL_KEYWORD.matcher(normalized).find()) {
            errors.add("ClickHouse 查询禁止使用 FINAL");
        }
        if (SELECT_STAR.matcher(normalized).find()) {
            errors.add("ClickHouse 查询禁止使用 SELECT *，必须显式列出字段");
        }
        if (JOIN_KEYWORD.matcher(normalized).find()) {
            errors.add("ClickHouse 查询禁止使用 JOIN");
        }
        validateFromTables(normalized, errors);
        validatePlaceholders(normalized, dateMode, errors);
        return List.copyOf(errors);
    }

    private static boolean startsWithSelect(String normalized) {
        if (!normalized.regionMatches(true, 0, "SELECT", 0, 6)) {
            return false;
        }
        return normalized.length() == 6 || !isIdentifierPart(normalized.charAt(6));
    }

    private static boolean isIdentifierPart(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_' || ch == '$';
    }

    private static void validateFromTables(String normalized, List<String> errors) {
        if (FROM_SUBQUERY.matcher(normalized).find()) {
            errors.add("FROM 子句禁止使用子查询");
        }
        Matcher matcher = FROM_CLAUSE.matcher(normalized);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            String token = matcher.group(1).replace("`", "");
            int dot = token.lastIndexOf('.');
            String tableName = (dot >= 0 ? token.substring(dot + 1) : token)
                    .toLowerCase(Locale.ROOT);
            if (RegisteredCkTable.findByTableName(tableName).isEmpty()) {
                errors.add("FROM 目标表未在 RegisteredCkTable 白名单中授权: " + tableName);
            }
        }
        if (!found && !FROM_SUBQUERY.matcher(normalized).find()) {
            errors.add("SQL 必须包含 FROM 子句");
        }
    }

    private static void validatePlaceholders(String normalized, ReportDateMode dateMode, List<String> errors) {
        if (!PORT_IDS.matcher(normalized).find()) {
            errors.add("SQL 必须包含 :portIds 占位符");
        }
        if (dateMode == ReportDateMode.AS_OF_DATE) {
            if (!AS_OF_DATE.matcher(normalized).find()) {
                errors.add("AS_OF_DATE 模式必须包含 :asOfDate 占位符");
            }
            return;
        }
        boolean hasStart = START_DATE.matcher(normalized).find();
        boolean hasEnd = END_DATE.matcher(normalized).find();
        if (!hasStart || !hasEnd) {
            errors.add("DATE_RANGE 模式必须同时包含 :startDate 与 :endDate 占位符");
        }
    }

    private static boolean containsComment(String cleaned) {
        return cleaned.contains("--") || cleaned.contains("/*") || cleaned.contains("*/")
                || cleaned.contains("#");
    }

    private static String stripStringLiterals(String sql, boolean[] unterminated) {
        StringBuilder out = new StringBuilder(sql.length());
        int i = 0;
        while (i < sql.length()) {
            char ch = sql.charAt(i);
            if (ch != '\'') {
                out.append(ch);
                i++;
                continue;
            }
            out.append(' ');
            i++;
            boolean closed = false;
            while (i < sql.length()) {
                char inner = sql.charAt(i);
                if (inner == '\\' && i + 1 < sql.length()) {
                    out.append(' ').append(sql.charAt(i + 1) == '\n' ? '\n' : ' ');
                    i += 2;
                    continue;
                }
                if (inner == '\'') {
                    if (i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                        out.append(' ').append(' ');
                        i += 2;
                        continue;
                    }
                    out.append(' ');
                    i++;
                    closed = true;
                    break;
                }
                out.append(inner == '\n' ? '\n' : ' ');
                i++;
            }
            if (!closed) {
                unterminated[0] = true;
            }
        }
        return out.toString();
    }
}
