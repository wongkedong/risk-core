package com.risk.platform.export;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

/**
 * 导出上限与批处理守卫辅助：单次全量导出硬上限 50,000 行、每批 2,000 行。
 */
public final class ExportGuardException {

    public static final long MAX_EXPORT_ROWS = 50_000L;
    public static final int BATCH_SIZE = 2_000;
    public static final String LIMIT_MESSAGE = "导出数据超过 50,000 行上限，请缩小日期或组合范围";

    private ExportGuardException() {
    }

    public static void requireWithinLimit(long totalRows) {
        if (totalRows > MAX_EXPORT_ROWS) {
            throw new BizException(ErrorCode.BAD_REQUEST, LIMIT_MESSAGE);
        }
    }
}
