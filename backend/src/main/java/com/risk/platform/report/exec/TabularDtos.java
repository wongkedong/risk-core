package com.risk.platform.report.exec;

import java.time.LocalDate;
import java.util.List;

/**
 * 台账查询与二维表格强类型协议集合（零 Map&lt;String, Object&gt; 接口契约）。
 */
public final class TabularDtos {

    private TabularDtos() {
    }

    /** 单个筛选参数：filterKey 必须命中已发布快照 filters 白名单。 */
    public record ReportFilterParam(String filterKey, String value) {
    }

    /** 台账查询/导出请求。 */
    public record ReportQueryRequest(
            List<String> portIds,
            LocalDate startDate,
            LocalDate endDate,
            List<ReportFilterParam> filters,
            Integer page,
            Integer size
    ) {
    }

    /** 输出列元数据。 */
    public record TabularColumnMeta(
            String columnKey,
            String title,
            String formatType,
            Integer decimalPlaces,
            String dictType,
            boolean visible
    ) {
    }

    /** 分页二维协议：列元数据 + 字符串单元格矩阵。 */
    public record TabularPageResponse(
            List<TabularColumnMeta> columns,
            List<List<String>> rows,
            int page,
            int size,
            long total
    ) {
    }
}
