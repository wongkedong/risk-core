package com.risk.platform.export;

import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.service.DictService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 导出值格式化器：与前端展示规则对齐（千分位/百分比/单位/字典码值翻译），空值统一 "--"。
 */
@Component
public class ExportValueFormatter {

    public static final String EMPTY = "--";
    private static final int DEFAULT_DECIMAL_PLACES = 2;
    private static final Pattern DATE_PREFIX = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})");

    private final DictService dictService;

    public ExportValueFormatter(DictService dictService) {
        this.dictService = dictService;
    }

    public String format(MetricValueItem item, MetricDefDto def) {
        if (item == null) {
            return EMPTY;
        }
        if (def != null && def.dictType() != null && !def.dictType().isBlank()) {
            String rawCode = rawCode(item);
            if (rawCode != null && !rawCode.trim().isEmpty()) {
                return translate(def.dictType(), rawCode);
            }
        }
        return formatMetricValue(item.numericValue(), item.textValue(), def);
    }

    public String formatMetricValue(BigDecimal numericValue, String textValue, MetricDefDto def) {
        String formatType = def == null || def.formatType() == null || def.formatType().isBlank()
                ? "" : def.formatType().trim().toUpperCase();
        int digits = decimalPlaces(def);
        String unit = def == null || def.unit() == null ? "" : def.unit();
        switch (formatType) {
            case "TEXT":
                return formatText(textValue);
            case "DATE":
                return formatDate(textValue);
            case "NAV":
            case "AMOUNT":
            case "NUMBER":
                return appendUnit(formatNumber(numericValue, digits), unit);
            case "RATIO":
                return formatNumber(numericValue, DEFAULT_DECIMAL_PLACES);
            case "PERCENT":
                return formatPercent(numericValue, digits, true);
            case "PERCENT_VALUE":
                return formatPercent(numericValue, digits, false);
            default:
                String text = formatText(textValue);
                if (!EMPTY.equals(text)) {
                    return text;
                }
                return appendUnit(formatNumber(numericValue, digits), unit);
        }
    }

    public String formatText(String value) {
        if (value == null) {
            return EMPTY;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? EMPTY : trimmed;
    }

    public String formatNumber(BigDecimal value, int digits) {
        if (value == null || digits < 0 || digits > 20) {
            return EMPTY;
        }
        String fixed = value.setScale(digits, RoundingMode.HALF_UP).toPlainString();
        int dot = fixed.indexOf('.');
        String intPart = dot < 0 ? fixed : fixed.substring(0, dot);
        String fracPart = dot < 0 ? "" : fixed.substring(dot + 1);
        String grouped = groupInteger(intPart);
        return fracPart.isEmpty() ? grouped : grouped + "." + fracPart;
    }

    public String formatDate(String value) {
        String text = formatText(value);
        if (EMPTY.equals(text)) {
            return EMPTY;
        }
        Matcher matcher = DATE_PREFIX.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        try {
            LocalDate.of(Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
        } catch (DateTimeException | NumberFormatException ex) {
            return EMPTY;
        }
        return matcher.group(1) + "-" + matcher.group(2) + "-" + matcher.group(3);
    }

    private String rawCode(MetricValueItem item) {
        if (item.textValue() != null && !item.textValue().isBlank()) {
            return item.textValue();
        }
        return item.numericValue() == null ? null : item.numericValue().toPlainString();
    }

    private String translate(String dictType, String rawCode) {
        if (dictService == null) {
            return rawCode;
        }
        List<DictGroupDto> groups = dictService.listEnabledGroups();
        if (groups == null) {
            return rawCode;
        }
        for (DictGroupDto group : groups) {
            if (group == null || !dictType.equals(group.getDictType()) || group.getItems() == null) {
                continue;
            }
            for (DictItemDto item : group.getItems()) {
                if (item != null && rawCode.equals(item.getDictCode())) {
                    return item.getDictLabel() == null ? rawCode : item.getDictLabel();
                }
            }
        }
        return rawCode;
    }

    private String formatPercent(BigDecimal value, int digits, boolean decimalScale) {
        if (value == null || digits < 0 || digits > 20) {
            return EMPTY;
        }
        BigDecimal scaled = decimalScale ? value.multiply(BigDecimal.valueOf(100)) : value;
        return scaled.setScale(digits, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private String appendUnit(String formatted, String unit) {
        String trimmed = unit == null ? "" : unit.trim();
        if (EMPTY.equals(formatted) || trimmed.isEmpty()) {
            return formatted;
        }
        return formatted + " " + trimmed;
    }

    private String groupInteger(String intPart) {
        boolean negative = intPart.startsWith("-");
        String digits = negative ? intPart.substring(1) : intPart;
        StringBuilder grouped = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                grouped.append(',');
            }
            grouped.append(digits.charAt(i));
        }
        return negative ? "-" + grouped : grouped.toString();
    }

    private int decimalPlaces(MetricDefDto def) {
        return def == null || def.decimalPlaces() == null
                ? DEFAULT_DECIMAL_PLACES : def.decimalPlaces();
    }
}
