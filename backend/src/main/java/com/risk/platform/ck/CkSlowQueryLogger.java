package com.risk.platform.ck;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/**
 * ClickHouse 慢查询统一观测：单次查询耗时 >= 3000ms 输出结构化 WARN 日志。
 */
public final class CkSlowQueryLogger {

    public static final long SLOW_THRESHOLD_MS = 3000L;
    private static final Logger log = LoggerFactory.getLogger(CkSlowQueryLogger.class);

    private CkSlowQueryLogger() {
    }

    public static <T> T timed(String sqlId, Supplier<T> action) {
        long startNanos = System.nanoTime();
        try {
            return action.get();
        } finally {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            logIfSlow(sqlId, elapsedMs);
        }
    }

    public static void logIfSlow(String sqlId, long elapsedMs) {
        if (elapsedMs >= SLOW_THRESHOLD_MS) {
            log.warn("CK_SLOW_QUERY sqlId={} durationMs={} thresholdMs={}",
                    sqlId, elapsedMs, SLOW_THRESHOLD_MS);
        }
    }
}
