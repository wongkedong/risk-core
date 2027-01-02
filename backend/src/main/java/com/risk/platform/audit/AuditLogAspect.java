package com.risk.platform.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.audit.entity.SysAuditLogEntity;
import com.risk.platform.audit.service.AuditLogAsyncWriter;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * @AuditLog 切面：统计耗时与慢标记、脱敏参数摘要、失败原样重抛，审计异常绝不影响主链路。
 */
@Aspect
@Component
public class AuditLogAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditLogAspect.class);
    private static final long SLOW_THRESHOLD_MS = 3000L;
    private static final int MAX_PARAMS_LENGTH = 500;
    private static final int MAX_ERROR_LENGTH = 300;
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final List<String> SECRET_KEY_PARTS =
            List.of("password", "pwd", "token", "secret");
    private static final List<String> SKIPPED_ARG_PREFIXES = List.of(
            "jakarta.servlet.", "org.springframework.web.multipart.",
            "org.springframework.validation.", "java.io.");

    private final AuditLogAsyncWriter asyncWriter;
    private final ObjectMapper objectMapper;
    private final LongSupplier nanoClock;

    @Autowired
    public AuditLogAspect(AuditLogAsyncWriter asyncWriter, ObjectMapper objectMapper) {
        this(asyncWriter, objectMapper, System::nanoTime);
    }

    AuditLogAspect(AuditLogAsyncWriter asyncWriter, ObjectMapper objectMapper,
                   LongSupplier nanoClock) {
        this.asyncWriter = asyncWriter;
        this.objectMapper = objectMapper;
        this.nanoClock = nanoClock;
    }

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long startNanos = nanoClock.getAsLong();
        try {
            Object result = joinPoint.proceed();
            safeRecord(joinPoint, auditLog, startNanos, null);
            return result;
        } catch (Throwable error) {
            safeRecord(joinPoint, auditLog, startNanos, error);
            throw error;
        }
    }

    private void safeRecord(ProceedingJoinPoint joinPoint, AuditLog auditLog,
                            long startNanos, Throwable error) {
        try {
            long durationMs = Math.max(0L, (nanoClock.getAsLong() - startNanos) / 1_000_000L);
            SysAuditLogEntity entry = new SysAuditLogEntity();
            entry.setUsername(resolveUsername(joinPoint));
            entry.setCategory(auditLog.category().name());
            entry.setAction(auditLog.action());
            entry.setParamsSummary(buildParamsSummary(joinPoint.getArgs()));
            entry.setDurationMs(durationMs);
            entry.setIsSlow(durationMs >= SLOW_THRESHOLD_MS);
            entry.setStatus(error == null ? STATUS_SUCCESS : STATUS_FAILED);
            entry.setErrorSummary(error == null ? null : summarizeError(error));
            asyncWriter.submit(entry);
        } catch (Throwable ex) {
            log.warn("审计记录生成失败，已忽略: category={} action={}",
                    auditLog.category(), auditLog.action(), ex);
        }
    }

    private String resolveUsername(ProceedingJoinPoint joinPoint) {
        UserPrincipal current = RequestContext.get();
        if (current != null && current.username() != null && !current.username().isBlank()) {
            return current.username();
        }
        Object[] args = joinPoint.getArgs();
        if (args == null) {
            return null;
        }
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            try {
                Method getter = arg.getClass().getMethod("getUsername");
                Object value = getter.invoke(arg);
                if (value instanceof String username && !username.isBlank()) {
                    return username.trim();
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // 参数无 username 属性时继续查找下一个参数
            }
        }
        return null;
    }

    private String buildParamsSummary(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> safeArgs = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            String className = arg.getClass().getName();
            boolean skipped = SKIPPED_ARG_PREFIXES.stream().anyMatch(className::startsWith);
            if (!skipped) {
                safeArgs.add(arg);
            }
        }
        if (safeArgs.isEmpty()) {
            return null;
        }
        try {
            JsonNode tree = objectMapper.valueToTree(safeArgs);
            maskSecrets(tree);
            return truncate(objectMapper.writeValueAsString(tree), MAX_PARAMS_LENGTH);
        } catch (Exception ex) {
            return truncate("[unserializable args count=" + safeArgs.size() + "]",
                    MAX_PARAMS_LENGTH);
        }
    }

    private void maskSecrets(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            Iterator<Map.Entry<String, JsonNode>> fields = objectNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                String key = field.getKey().toLowerCase(Locale.ROOT);
                boolean secret = SECRET_KEY_PARTS.stream().anyMatch(key::contains);
                if (secret) {
                    objectNode.put(field.getKey(), "***");
                } else {
                    maskSecrets(field.getValue());
                }
            }
        } else if (node instanceof ArrayNode arrayNode) {
            for (JsonNode child : arrayNode) {
                maskSecrets(child);
            }
        }
    }

    private String summarizeError(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return truncate(error.getClass().getName(), MAX_ERROR_LENGTH);
        }
        return truncate(message, MAX_ERROR_LENGTH);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
