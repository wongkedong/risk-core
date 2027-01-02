package com.risk.platform.audit.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.audit.dto.AuditLogDto;
import com.risk.platform.audit.entity.SysAuditLogEntity;
import com.risk.platform.audit.mapper.mysql.SysAuditLogMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/**
 * 审计日志只读查询服务：支持时间、操作人、分类、仅慢、仅失败筛选与分页。
 */
@Service
public class AuditLogQueryService {

    private static final int MAX_PAGE_SIZE = 200;
    private static final DateTimeFormatter SPACE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysAuditLogMapper auditLogMapper;

    public AuditLogQueryService(SysAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    public PageResult<AuditLogDto> pageLogs(String startTime, String endTime, String username,
                                            String category, boolean onlySlow, boolean onlyFailed,
                                            int page, int size) {
        LocalDateTime start = parseTime(startTime, false);
        LocalDateTime end = parseTime(endTime, true);
        if (start != null && end != null && start.isAfter(end)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "开始时间不能晚于结束时间");
        }
        String normalizedUsername = username == null || username.isBlank() ? null : username.trim();
        String normalizedCategory = normalizeCategory(category);
        int safePage = Math.max(page, 1);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        long total = auditLogMapper.countLogs(start, end, normalizedUsername,
                normalizedCategory, onlySlow, onlyFailed);
        if (total == 0) {
            return PageResult.empty(safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<SysAuditLogEntity> rows = auditLogMapper.selectLogs(start, end, normalizedUsername,
                normalizedCategory, onlySlow, onlyFailed, offset, safeSize);
        List<AuditLogDto> items = rows == null ? List.of() : rows.stream().map(this::toDto).toList();
        return PageResult.of(items, safePage, safeSize, total);
    }

    private String normalizeCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(com.risk.platform.audit.AuditCategory.class, normalized).name();
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的审计分类: " + category);
        }
    }

    private LocalDateTime parseTime(String rawValue, boolean endOfRange) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        String value = rawValue.trim();
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value);
                return endOfRange ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            String normalized = value.contains("T") ? value : value.replace(' ', 'T');
            if (normalized.length() == 16) {
                normalized = normalized + ":00";
            }
            if (normalized.endsWith("Z") || normalized.matches(".*[+-]\\d{2}:\\d{2}$")) {
                Instant instant = OffsetDateTime.parse(normalized).toInstant();
                return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
            }
            if (normalized.length() > 19 && normalized.charAt(19) == '.') {
                return LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            }
            if (normalized.length() == 19 && normalized.charAt(10) == 'T') {
                return LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            }
            return LocalDateTime.parse(normalized, SPACE_TIME);
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "时间格式非法: " + rawValue);
        }
    }

    private AuditLogDto toDto(SysAuditLogEntity entity) {
        AuditLogDto dto = new AuditLogDto();
        dto.setId(entity.getId());
        dto.setUsername(entity.getUsername());
        dto.setCategory(entity.getCategory());
        dto.setAction(entity.getAction());
        dto.setParamsSummary(entity.getParamsSummary());
        dto.setDurationMs(entity.getDurationMs());
        dto.setIsSlow(entity.getIsSlow());
        dto.setStatus(entity.getStatus());
        dto.setErrorSummary(entity.getErrorSummary());
        dto.setCreatedAt(entity.getCreatedAt());
        return dto;
    }
}
