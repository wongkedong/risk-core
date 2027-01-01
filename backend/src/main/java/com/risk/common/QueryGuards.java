package com.risk.common;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 分析切片通用查询参数守卫：组合数、日期区间与分页上限的单一事实源。
 */
public final class QueryGuards {

    /** 单次批量查询组合数上限（与前端 ContextBar multiple-limit=20 对齐）。 */
    public static final int MAX_BATCH_PORTFOLIOS = 20;

    private QueryGuards() {
    }

    /** 去空、去重并校验组合 ID 列表：至少 1 个有效组合且不超过批量上限。 */
    public static List<String> normalizePortIds(List<String> portIds) {
        if (portIds == null || portIds.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        for (String portId : portIds) {
            if (portId == null || portId.isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合");
            }
            distinct.add(portId.trim());
        }
        if (distinct.size() > MAX_BATCH_PORTFOLIOS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单次最多支持查询 20 个组合");
        }
        return List.copyOf(distinct);
    }

    /** 校验日期区间：非空、起点不晚于终点、跨度不超过 maxDays 天。 */
    public static void requireDateRange(LocalDate startDate, LocalDate endDate, long maxDays) {
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 和 endDate 不能为空");
        }
        if (startDate.isAfter(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) > maxDays) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期区间跨度不能超过 " + maxDays + " 天");
        }
    }

    /** 校验分页参数：page >= 1 且 size 在 1~maxSize 之间。 */
    public static void requirePaging(int page, int size, int maxSize) {
        if (page < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        if (size < 1 || size > maxSize) {
            throw new BizException(ErrorCode.BAD_REQUEST, "size 必须在 1~" + maxSize + " 之间");
        }
    }
}
