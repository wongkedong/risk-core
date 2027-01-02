package com.risk.platform.report.dto;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.Locale;

/**
 * 台账日期消费模式：截面日或日期区间。
 */
public enum ReportDateMode {

    AS_OF_DATE,
    DATE_RANGE;

    public static ReportDateMode fromValue(String value) {
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "dateMode 不能为空，仅支持 AS_OF_DATE 或 DATE_RANGE");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (ReportDateMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        throw new BizException(ErrorCode.BAD_REQUEST, "dateMode 仅支持 AS_OF_DATE 或 DATE_RANGE");
    }
}
