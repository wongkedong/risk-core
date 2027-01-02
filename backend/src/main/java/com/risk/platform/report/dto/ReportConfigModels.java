package com.risk.platform.report.dto;

import java.util.List;

/**
 * 台账配置与试运行强类型模型集合（零 Map&lt;String, Object&gt; 契约）。
 */
public final class ReportConfigModels {

    private ReportConfigModels() {
    }

    /** 轻量筛选定义：filterKey 对应 SQL 模板中的命名占位符。 */
    public record ReportFilterDef(
            String filterKey,
            String label,
            String filterType,
            String dictType,
            Boolean required,
            String defaultValue
    ) {
    }

    /** 列配置定义：与试运行 ResultSetMetaData 推演列对齐。 */
    public record ReportColumnDef(
            String columnKey,
            String title,
            String formatType,
            Integer decimalPlaces,
            String dictType,
            Boolean visible
    ) {
    }

    /** 统一菜单挂载配置（SQL_REPORT 与 NATIVE 菜单属性同构）。 */
    public record ReportMenuConfig(
            String menuCode,
            String menuName,
            String menuType,
            String groupKey,
            String parentMenuKey,
            String routePath,
            String contextMode,
            String permissionCode,
            Integer sortOrder
    ) {
    }

    /** 由试运行 ResultSetMetaData 自动推演的列信息。 */
    public record InferredColumnDto(
            String columnKey,
            String sqlType,
            String inferredFormatType,
            boolean nullable,
            int precision,
            int scale
    ) {
    }

    /** 试运行预览行（按列顺序输出字符串单元格）。 */
    public record DryRunRow(List<String> values) {
    }

    /** 试运行返回结果：推演列 + 前 5 行预览。 */
    public record DryRunResultDto(
            List<InferredColumnDto> columns,
            List<DryRunRow> rows
    ) {
    }
}
