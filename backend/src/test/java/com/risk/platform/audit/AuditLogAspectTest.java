package com.risk.platform.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.platform.audit.entity.SysAuditLogEntity;
import com.risk.platform.audit.mapper.mysql.SysAuditLogMapper;
import com.risk.platform.audit.service.AuditLogAsyncWriter;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase 4B Task 2 单元测试：参数脱敏、isSlow 标记、异常重抛与审计降级。
 */
class AuditLogAspectTest {

    private AuditLogAsyncWriter asyncWriter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        asyncWriter = mock(AuditLogAsyncWriter.class);
        objectMapper = new ObjectMapper().findAndRegisterModules();
        RequestContext.clear();
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    private static LongSupplier clockAfter(long elapsedNanos) {
        AtomicInteger calls = new AtomicInteger();
        return () -> calls.getAndIncrement() == 0 ? 0L : elapsedNanos;
    }

    private static AuditLog annotationOf(String methodName, Class<?>... argTypes) {
        try {
            return TargetMethods.class.getDeclaredMethod(methodName, argTypes)
                    .getAnnotation(AuditLog.class);
        } catch (NoSuchMethodException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private SysAuditLogEntity captureSubmitted() {
        ArgumentCaptor<SysAuditLogEntity> captor = ArgumentCaptor.forClass(SysAuditLogEntity.class);
        verify(asyncWriter).submit(captor.capture());
        return captor.getValue();
    }

    @Test
    void masksPasswordTokenAndSecretFieldsAndTruncatesParams() throws Throwable {
        AuditLogAspect aspect = new AuditLogAspect(asyncWriter, objectMapper, clockAfter(12_000_000L));
        CredentialRequest request = new CredentialRequest();
        request.setUsername("tester");
        request.setPassword("Risk@123456");
        request.setPwd("pwd-secret");
        request.setToken("jwt-token-value");
        request.setSecret("top-secret");
        request.setRemark("x".repeat(800));
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[]{request});
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = aspect.around(joinPoint, annotationOf("save", CredentialRequest.class));

        assertEquals("ok", result);
        SysAuditLogEntity entity = captureSubmitted();
        assertEquals("tester", entity.getUsername());
        assertEquals("ADMIN_WRITE", entity.getCategory());
        assertEquals("修改字典", entity.getAction());
        assertEquals("SUCCESS", entity.getStatus());
        assertEquals(12L, entity.getDurationMs());
        assertFalse(entity.getIsSlow());
        assertTrue(entity.getParamsSummary().contains("\"password\":\"***\""));
        assertTrue(entity.getParamsSummary().contains("\"pwd\":\"***\""));
        assertTrue(entity.getParamsSummary().contains("\"token\":\"***\""));
        assertTrue(entity.getParamsSummary().contains("\"secret\":\"***\""));
        assertFalse(entity.getParamsSummary().contains("Risk@123456"));
        assertFalse(entity.getParamsSummary().contains("jwt-token-value"));
        assertTrue(entity.getParamsSummary().length() <= 500);
    }

    @Test
    void marksSlowWhenDurationAtLeastThreeSeconds() throws Throwable {
        AuditLogAspect aspect = new AuditLogAspect(asyncWriter, objectMapper, clockAfter(3_200_000_000L));
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"P001"});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.around(joinPoint, annotationOf("query", String.class));

        SysAuditLogEntity entity = captureSubmitted();
        assertEquals(3200L, entity.getDurationMs());
        assertTrue(entity.getIsSlow());
        assertEquals("QUERY", entity.getCategory());
        assertEquals("SUCCESS", entity.getStatus());
    }

    @Test
    void recordsFailureAndRethrowsOriginalExceptionWithTruncatedError() throws Throwable {
        AuditLogAspect aspect = new AuditLogAspect(asyncWriter, objectMapper, clockAfter(5_000_000L));
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        BizException failure = new BizException(ErrorCode.BAD_REQUEST, "e".repeat(400));
        when(joinPoint.getArgs()).thenReturn(new Object[]{"P002"});
        when(joinPoint.proceed()).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotationOf("query", String.class)));

        assertSame(failure, thrown);
        SysAuditLogEntity entity = captureSubmitted();
        assertEquals("FAILED", entity.getStatus());
        assertFalse(entity.getIsSlow());
        assertTrue(entity.getErrorSummary().length() <= 300);
        assertEquals(300, entity.getErrorSummary().length());
    }

    @Test
    void writerFailureIsSwallowedAndBusinessResultStillReturned() throws Throwable {
        doThrow(new RuntimeException("audit storage down")).when(asyncWriter).submit(any());
        AuditLogAspect aspect = new AuditLogAspect(asyncWriter, objectMapper, clockAfter(1_000_000L));
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"P001"});
        when(joinPoint.proceed()).thenReturn("business-ok");

        Object result = assertDoesNotThrow(
                () -> aspect.around(joinPoint, annotationOf("query", String.class)));
        assertEquals("business-ok", result);
    }

    @Test
    void asyncWriterSwallowsMapperFailureAndShutdownSubmission() throws Throwable {
        SysAuditLogMapper mapper = mock(SysAuditLogMapper.class);
        when(mapper.insert(any(SysAuditLogEntity.class))).thenThrow(new RuntimeException("db down"));
        AuditLogAsyncWriter writer = new AuditLogAsyncWriter(mapper);
        SysAuditLogEntity entity = new SysAuditLogEntity();
        entity.setCategory("QUERY");
        entity.setAction("产品总览明细查询");
        assertDoesNotThrow(() -> writer.submit(entity));
        assertDoesNotThrow(() -> writer.shutdown());
        assertDoesNotThrow(() -> writer.submit(entity));
    }

    static class TargetMethods {
        @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改字典")
        void save(CredentialRequest request) {
        }

        @AuditLog(category = AuditCategory.QUERY, action = "查询")
        void query(String portId) {
        }
    }

    static class CredentialRequest {
        private String username;
        private String password;
        private String pwd;
        private String token;
        private String secret;
        private String remark;

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getPwd() {
            return pwd;
        }

        public void setPwd(String pwd) {
            this.pwd = pwd;
        }

        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getRemark() {
            return remark;
        }

        public void setRemark(String remark) {
            this.remark = remark;
        }
    }
}
