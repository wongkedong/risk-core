package com.risk.platform.report.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportEnrichmentType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 台账草稿配置归一化与菜单挂载合法性策略（投资分析分组白名单校验）。
 */
public final class ReportDraftNormalizer {

    private static final String GROUP_INVESTMENT = "INVESTMENT_ANALYSIS";
    private static final String MENU_TYPE_SQL_REPORT = "SQL_REPORT";
    private static final String DEFAULT_PARENT_MENU = "ledger-reports";
    private static final Set<String> ALLOWED_PARENT_MENUS =
            Set.of("ledger-reports", "portfolio-analysis");
    private static final Set<String> FILTER_TYPES = Set.of("TEXT", "SELECT", "BOOLEAN");

    private ReportDraftNormalizer() {
    }

    public static ReportMenuConfig normalizeMenuConfig(String reportCode, String reportName,
                                                       ReportMenuConfig raw) {
        String groupKey = raw == null || isBlank(raw.groupKey())
                ? GROUP_INVESTMENT : raw.groupKey().trim();
        if (!GROUP_INVESTMENT.equals(groupKey)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "台账仅允许挂载在 INVESTMENT_ANALYSIS 投资分析分组下");
        }
        String parentMenuKey = raw == null || isBlank(raw.parentMenuKey())
                ? DEFAULT_PARENT_MENU : raw.parentMenuKey().trim();
        if (!ALLOWED_PARENT_MENUS.contains(parentMenuKey)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "台账挂载目标主菜单非法: " + parentMenuKey
                            + "，仅允许挂载至投资分析下的 ledger-reports 或 portfolio-analysis");
        }
        String menuType = raw == null || isBlank(raw.menuType())
                ? MENU_TYPE_SQL_REPORT : raw.menuType().trim().toUpperCase(Locale.ROOT);
        if (!MENU_TYPE_SQL_REPORT.equals(menuType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "台账菜单类型必须为 SQL_REPORT");
        }
        String menuCode = raw == null || isBlank(raw.menuCode())
                ? "report:" + reportCode : raw.menuCode().trim();
        String menuName = raw == null || isBlank(raw.menuName())
                ? reportName : raw.menuName().trim();
        String routePath = raw == null || isBlank(raw.routePath())
                ? "/reports/" + reportCode : raw.routePath().trim();
        String contextMode = raw == null || isBlank(raw.contextMode())
                ? "portfolio-date" : raw.contextMode().trim();
        String permissionCode = raw == null || isBlank(raw.permissionCode())
                ? "menu:report:" + reportCode : raw.permissionCode().trim();
        Integer sortOrder = raw == null || raw.sortOrder() == null ? 10 : raw.sortOrder();
        return new ReportMenuConfig(menuCode, menuName, menuType, groupKey, parentMenuKey,
                routePath, contextMode, permissionCode, sortOrder);
    }

    public static List<ReportEnrichmentType> normalizeEnrichments(List<ReportEnrichmentType> raw) {
        if (raw == null) {
            return List.of();
        }
        LinkedHashSet<ReportEnrichmentType> distinct = new LinkedHashSet<>();
        for (ReportEnrichmentType type : raw) {
            if (type == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "enrichmentTypes 不能包含空值");
            }
            distinct.add(type);
        }
        return List.copyOf(distinct);
    }

    public static List<ReportFilterDef> normalizeFilters(List<ReportFilterDef> raw) {
        if (raw == null) {
            return List.of();
        }
        List<ReportFilterDef> result = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (ReportFilterDef filter : raw) {
            if (filter == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "filters 不能包含空项");
            }
            String key = requireText(filter.filterKey(), "filterKey 不能为空");
            if (!key.matches("^[A-Za-z_][A-Za-z0-9_]*$")) {
                throw new BizException(ErrorCode.BAD_REQUEST, "filterKey 仅允许字母数字下划线: " + key);
            }
            if (!keys.add(key)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "filterKey 重复: " + key);
            }
            String label = isBlank(filter.label()) ? key : filter.label().trim();
            String type = isBlank(filter.filterType())
                    ? "TEXT" : filter.filterType().trim().toUpperCase(Locale.ROOT);
            if (!FILTER_TYPES.contains(type)) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "筛选类型仅支持 TEXT/SELECT/BOOLEAN: " + filter.filterType());
            }
            result.add(new ReportFilterDef(key, label, type, blankToNull(filter.dictType()),
                    Boolean.TRUE.equals(filter.required()),
                    filter.defaultValue() == null ? "" : filter.defaultValue()));
        }
        return List.copyOf(result);
    }

    public static List<ReportColumnDef> normalizeColumns(List<ReportColumnDef> raw) {
        if (raw == null) {
            return List.of();
        }
        List<ReportColumnDef> result = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (ReportColumnDef column : raw) {
            if (column == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "columns 不能包含空项");
            }
            String key = requireText(column.columnKey(), "columnKey 不能为空");
            if (!keys.add(key)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "columnKey 重复: " + key);
            }
            String title = isBlank(column.title()) ? key : column.title().trim();
            String formatType = isBlank(column.formatType())
                    ? "TEXT" : column.formatType().trim().toUpperCase(Locale.ROOT);
            Integer decimalPlaces = column.decimalPlaces() == null ? 2 : column.decimalPlaces();
            if (decimalPlaces < 0 || decimalPlaces > 8) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "列 " + key + " 的 decimalPlaces 必须在 0~8 之间");
            }
            result.add(new ReportColumnDef(key, title, formatType, decimalPlaces,
                    blankToNull(column.dictType()),
                    column.visible() == null || column.visible()));
        }
        return List.copyOf(result);
    }

    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public static String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    public static String requireText(String value, String message) {
        if (isBlank(value)) {
            throw new BizException(ErrorCode.BAD_REQUEST, message);
        }
        return value.trim();
    }
}
