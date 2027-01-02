package com.risk.platform.export;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * 导出并发信号量：全局上限 3、单用户上限 1，超限抛 TOO_MANY_REQUESTS(429)。
 */
@Component
public class ExportConcurrencyGuard {

    public static final int MAX_GLOBAL = 3;

    private final Set<Long> activeUsers = new HashSet<>();
    private int activeGlobal = 0;

    public synchronized Permit acquire(Long userId) {
        if (userId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "导出用户信息缺失");
        }
        if (activeUsers.contains(userId)) {
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS, "当前用户已有导出任务进行中，请稍后重试");
        }
        if (activeGlobal >= MAX_GLOBAL) {
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS, "当前导出并发已满，请稍后重试");
        }
        activeUsers.add(userId);
        activeGlobal++;
        return new Permit(userId);
    }

    public synchronized void release(Long userId) {
        if (userId != null && activeUsers.remove(userId)) {
            activeGlobal = Math.max(0, activeGlobal - 1);
        }
    }

    public final class Permit implements AutoCloseable {

        private final Long userId;
        private boolean released;

        private Permit(Long userId) {
            this.userId = userId;
        }

        @Override
        public void close() {
            if (released) {
                return;
            }
            released = true;
            release(userId);
        }
    }
}
