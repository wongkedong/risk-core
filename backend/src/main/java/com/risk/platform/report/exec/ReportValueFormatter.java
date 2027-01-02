package com.risk.platform.report.exec;

import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 台账单元格格式化器：数值按 BigDecimal + decimalPlaces 精确格式化，字典列支持查询透传与导出翻译。
 */
final class ReportValueFormatter {

    private static final int DEFAULT_DECIMAL_PLACES = 2;
    private static final Pattern DATE_PREFIX = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})");

    private ReportValueFormatter() {
    }

    static String format(Object raw, ReportColumnDef column, Map<String, Map<String, String>> dictIndex,
                         boolean translateDict) {
        if (raw == null) {
            return null;
        }
        String dictType = column.dictType();
        if (dictType != null && !dictType.isBlank()) {
            String rawText = rawText(raw);
            if (translateDict && dictIndex != null) {
                Map<String, String> labels = dictIndex.get(dictType.trim());
                if (labels != null && rawText != null) {
                    String label = labels.get(rawText);
                    if (label != null) {
                        return label;
                    }
                }
            }
            return rawText;
        }
        String formatType = column.formatType() == null
                ? "TEXT" : column.formatType().trim().toUpperCase(Locale.ROOT);
        int digits = decimalPlaces(column);
        return switch (formatType) {
            case "DATE" -> formatDate(raw);
            case "NAV", "AMOUNT", "NUMBER" -> formatNumber(raw, digits);
            case "RATIO" -> formatNumber(raw, column.decimalPlaces() == null
                    ? DEFAULT_DECIMAL_PLACES : column.decimalPlaces());
            case "PERCENT" -> formatPercent(raw, digits, true);
            case "PERCENT_VALUE" -> formatPercent(raw, digits, false);
            default -> rawText(raw);
        };
    }

    static String inferFormatType(String columnKey, Object sample) {
        String key = columnKey == null ? "" : columnKey.toUpperCase(Locale.ROOT);
        if (key.contains("DATE") || key.contains("TIME")) {
            return "DATE";
        }
        if (sample instanceof Number || sample instanceof BigDecimal) {
            return "NUMBER";
        }
        if (sample instanceof java.sql.Date || sample instanceof java.sql.Timestamp
                || sample instanceof LocalDate) {
            return "DATE";
        }
        return "TEXT";
    }

    static String rawText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toString();
        }
        return String.valueOf(value);
    }

    private static String formatDate(Object value) {
        if (value instanceof LocalDate date) {
            return date.toString();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate().toString();
        }
        String text = String.valueOf(value).trim();
        Matcher matcher = DATE_PREFIX.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        try {
            return LocalDate.of(Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3))).toString();
        } catch (DateTimeException | NumberFormatException ex) {
            return text;
        }
    }

    private static String formatNumber(Object raw, int digits) {
        BigDecimal decimal = toBigDecimal(raw);
        if (decimal == null) {
            return rawText(raw);
        }
        return decimal.setScale(safeDigits(digits), RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatPercent(Object raw, int digits, boolean decimalScale) {
        BigDecimal decimal = toBigDecimal(raw);
        if (decimal == null) {
            return rawText(raw);
        }
        BigDecimal scaled = decimalScale ? decimal.multiply(BigDecimal.valueOf(100)) : decimal;
        return scaled.setScale(safeDigits(digits), RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private static BigDecimal toBigDecimal(Object raw) {
        if (raw instanceof BigDecimal decimal) {
            return decimal;
        }
        if (raw instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (raw instanceof String text) {
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static int decimalPlaces(ReportColumnDef column) {
        return safeDigits(column.decimalPlaces() == null
                ? DEFAULT_DECIMAL_PLACES : column.decimalPlaces());
    }

    private static int safeDigits(int digits) {
        return Math.max(0, Math.min(digits, 8));
    }
}
