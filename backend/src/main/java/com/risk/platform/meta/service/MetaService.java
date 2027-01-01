package com.risk.platform.meta.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.meta.dto.DictItemDto;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.dto.SystemContextDto;
import com.risk.platform.meta.mapper.ck.PortfolioMetaCkMapper;
import com.risk.platform.meta.mapper.mysql.SysConfigMapper;
import com.risk.platform.meta.mapper.mysql.SysDictMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 平台元数据服务：系统平台日读写、静态字典缓存与组合主数据缓存（含权限过滤）。
 */
@Service
public class MetaService {

    static final String KEY_PLATFORM_DATE = "platform_date";
    static final String KEY_DEFAULT_DATE_RANGE_DAYS = "default_date_range_days";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SysConfigMapper sysConfigMapper;
    private final SysDictMapper sysDictMapper;
    private final PortfolioMetaCkMapper portfolioMetaCkMapper;
    private final PortfolioAccessPolicy portfolioAccessPolicy;

    private final Cache<LocalDate, List<PortfolioItemDto>> portfolioCache = Caffeine.newBuilder()
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .maximumSize(32)
            .build();
    private final Cache<String, List<DictItemDto>> dictCache = Caffeine.newBuilder()
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .maximumSize(1000)
            .build();

    public MetaService(SysConfigMapper sysConfigMapper,
                       SysDictMapper sysDictMapper,
                       PortfolioMetaCkMapper portfolioMetaCkMapper,
                       PortfolioAccessPolicy portfolioAccessPolicy) {
        this.sysConfigMapper = sysConfigMapper;
        this.sysDictMapper = sysDictMapper;
        this.portfolioMetaCkMapper = portfolioMetaCkMapper;
        this.portfolioAccessPolicy = portfolioAccessPolicy;
    }

    public SystemContextDto getSystemContext() {
        return new SystemContextDto(currentPlatformDate(), currentDefaultDateRangeDays());
    }

    public SystemContextDto updatePlatformDate(LocalDate platformDate) {
        assertPlatformDateWritable();
        if (platformDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "平台日不能为空");
        }
        int updated = sysConfigMapper.updateConfigValue(KEY_PLATFORM_DATE, platformDate.toString());
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "配置项不存在: " + KEY_PLATFORM_DATE);
        }
        portfolioCache.invalidateAll();
        return new SystemContextDto(platformDate, currentDefaultDateRangeDays());
    }

    /**
     * 平台日写入权限钩子：当前阶段仅要求已登录用户放行，后续接入 ADMIN 角色拦截。
     */
    private void assertPlatformDateWritable() {
        // TODO(auth): 后续管理权限阶段在此校验 ADMIN 角色
        if (RequestContext.get() == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
    }

    public List<DictItemDto> listDictItems(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "dictType 不能为空");
        }
        return dictCache.get(dictType.trim(), this::loadDictItems);
    }

    public List<PortfolioItemDto> listPortfolios(String keyword) {
        LocalDate platformDate = currentPlatformDate();
        List<PortfolioItemDto> cachedPortfolios = portfolioCache.get(platformDate, this::loadPortfolioItems);

        List<String> portIds = cachedPortfolios.stream().map(PortfolioItemDto::getPortId).toList();
        Set<String> readableIds = portfolioAccessPolicy.filterReadable(portIds);

        String normalizedKeyword = (keyword == null || keyword.isBlank())
                ? null : keyword.trim().toLowerCase(Locale.ROOT);
        List<PortfolioItemDto> result = new ArrayList<>();
        for (PortfolioItemDto item : cachedPortfolios) {
            if (readableIds == null || !readableIds.contains(item.getPortId())) {
                continue;
            }
            if (normalizedKeyword != null && !matchesKeyword(item, normalizedKeyword)) {
                continue;
            }
            result.add(item);
        }
        return List.copyOf(result);
    }

    private LocalDate currentPlatformDate() {
        String value = readRequiredConfig(KEY_PLATFORM_DATE);
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "平台日配置格式非法: " + value);
        }
    }

    private int currentDefaultDateRangeDays() {
        String value = readRequiredConfig(KEY_DEFAULT_DATE_RANGE_DAYS);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "默认区间天数配置格式非法: " + value);
        }
    }

    private String readRequiredConfig(String configKey) {
        String value = sysConfigMapper.findConfigValue(configKey);
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.NOT_FOUND, "配置项不存在: " + configKey);
        }
        return value;
    }

    private List<DictItemDto> loadDictItems(String dictType) {
        List<DictItemDto> items = sysDictMapper.findEnabledByType(dictType);
        return items == null ? List.of() : List.copyOf(items);
    }

    private List<PortfolioItemDto> loadPortfolioItems(LocalDate platformDate) {
        List<PortfolioItemDto> rows = portfolioMetaCkMapper.findValidPortfolios(platformDate);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Map<String, PortfolioItemDto> deduplicated = new LinkedHashMap<>();
        for (PortfolioItemDto row : rows) {
            if (row == null || row.getPortId() == null || row.getPortId().isBlank()) {
                continue;
            }
            row.setManagers(normalizeManagers(row.getManagers()));
            deduplicated.put(row.getPortId(), row);
        }
        return List.copyOf(deduplicated.values());
    }

    /** dwd_ptl_info.MANAGERS 存在 {"label":"投资经理5 ","key":"panqing"} 形态，提取可读 label 并去空白。 */
    private static String normalizeManagers(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return trimmed.isEmpty() ? null : trimmed;
        }
        try {
            JsonNode node = JSON.readTree(trimmed);
            for (String field : new String[]{"label", "key"}) {
                JsonNode value = node.get(field);
                if (value != null && value.isTextual()) {
                    String text = value.asText().trim();
                    if (!text.isEmpty()) {
                        return text;
                    }
                }
            }
        } catch (Exception ignored) {
            // 非法 JSON 按原始文本展示，不影响主数据加载
        }
        return trimmed;
    }

    private boolean matchesKeyword(PortfolioItemDto item, String normalizedKeyword) {
        return containsIgnoreCase(item.getPortId(), normalizedKeyword)
                || containsIgnoreCase(item.getPortName(), normalizedKeyword)
                || containsIgnoreCase(item.getPortRe(), normalizedKeyword);
    }

    private boolean containsIgnoreCase(String value, String normalizedKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(normalizedKeyword);
    }

    void clearPortfolioCache() {
        portfolioCache.invalidateAll();
    }

    void clearDictCache() {
        dictCache.invalidateAll();
    }
}
