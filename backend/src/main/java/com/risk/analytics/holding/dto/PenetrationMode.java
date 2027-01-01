package com.risk.analytics.holding.dto;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.List;
import java.util.Locale;

/**
 * 持仓四态穿透口径枚举：按 PENETRATE_TYPE 码值组合精确映射。
 */
public enum PenetrationMode {

    DIRECT("穿透前（直投）", List.of("00", "01", "02")),
    SELF_ONLY("仅自主穿透", List.of("00", "11", "02")),
    OUTSOURCED_ONLY("仅委外穿透", List.of("00", "01", "12")),
    FULL("全穿透", List.of("00", "11", "12"));

    private final String displayName;
    private final List<String> penetrateTypes;

    PenetrationMode(String displayName, List<String> penetrateTypes) {
        this.displayName = displayName;
        this.penetrateTypes = penetrateTypes;
    }

    public String displayName() {
        return displayName;
    }

    public List<String> penetrateTypes() {
        return penetrateTypes;
    }

    public static PenetrationMode parse(String value) {
        if (value == null || value.isBlank()) {
            return DIRECT;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的穿透模式: " + value);
        }
    }
}
