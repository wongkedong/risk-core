package com.risk.platform.export;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.config.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Phase 4B Task 2 单元测试：单用户与全局导出并发超限均返回 TOO_MANY_REQUESTS(429)。
 */
class ExportConcurrencyGuardTest {

    @Test
    void sameUserSecondAcquireIsRejectedWithTooManyRequests() {
        ExportConcurrencyGuard guard = new ExportConcurrencyGuard();
        ExportConcurrencyGuard.Permit first = guard.acquire(1L);

        BizException ex = assertThrows(BizException.class, () -> guard.acquire(1L));
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());
        assertEquals(429, ex.getErrorCode().getHttpStatus());
        ResponseEntity<?> response = new GlobalExceptionHandler().handleBizException(ex);
        assertEquals(429, response.getStatusCode().value());

        first.close();
        assertDoesNotThrow(() -> guard.acquire(1L).close());
    }

    @Test
    void globalConcurrencyLimitRejectsFourthUserAndReleasesOnClose() {
        ExportConcurrencyGuard guard = new ExportConcurrencyGuard();
        ExportConcurrencyGuard.Permit p1 = guard.acquire(1L);
        ExportConcurrencyGuard.Permit p2 = guard.acquire(2L);
        ExportConcurrencyGuard.Permit p3 = guard.acquire(3L);

        BizException ex = assertThrows(BizException.class, () -> guard.acquire(4L));
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());

        p2.close();
        assertDoesNotThrow(() -> {
            ExportConcurrencyGuard.Permit p4 = guard.acquire(4L);
            p4.close();
        });
        p1.close();
        p3.close();
    }

    @Test
    void doubleCloseDoesNotLeakOrOverReleaseGlobalCapacity() {
        ExportConcurrencyGuard guard = new ExportConcurrencyGuard();
        ExportConcurrencyGuard.Permit permit = guard.acquire(10L);
        permit.close();
        permit.close();

        ExportConcurrencyGuard.Permit a = guard.acquire(1L);
        ExportConcurrencyGuard.Permit b = guard.acquire(2L);
        ExportConcurrencyGuard.Permit c = guard.acquire(3L);
        assertThrows(BizException.class, () -> guard.acquire(4L));
        a.close();
        b.close();
        c.close();
    }
}
