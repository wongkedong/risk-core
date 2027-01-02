package com.risk.platform.report.exec;

import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportDateMode;

import java.util.List;

/**
 * 统一菜单定义 DTO：SQL_REPORT 台账与原生 NATIVE 菜单属性完全同构。
 */
public record UnifiedReportMenuDto(
        String menuCode,
        String menuName,
        String menuType,
        String groupKey,
        String parentMenuKey,
        String routePath,
        String contextMode,
        String permissionCode,
        Integer sortOrder,
        String reportCode,
        ReportDateMode dateMode,
        List<ReportFilterDef> filters
) {
}
