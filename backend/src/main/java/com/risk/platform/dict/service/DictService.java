package com.risk.platform.dict.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.dto.SaveDictRequest;
import com.risk.platform.dict.entity.SysDictEntity;
import com.risk.platform.dict.mapper.mysql.SysDictMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 统一数据字典服务：启用字典分组读取（内存短 TTL 缓存）+ 管理 CRUD（写后立即失效缓存）。
 */
@Service
public class DictService {

    private static final Duration GROUP_CACHE_TTL = Duration.ofMinutes(5);
    private static final String GROUP_CACHE_KEY = "enabled-groups";
    private static final int MAX_PAGE_SIZE = 200;

    private final SysDictMapper sysDictMapper;
    private final Cache<String, List<DictGroupDto>> groupCache = Caffeine.newBuilder()
            .expireAfterWrite(GROUP_CACHE_TTL)
            .maximumSize(4)
            .build();

    public DictService(SysDictMapper sysDictMapper) {
        this.sysDictMapper = sysDictMapper;
    }

    /** 已登录可调：返回按 dictType 分组的全量启用字典（短 TTL 缓存）。 */
    public List<DictGroupDto> listEnabledGroups() {
        List<DictGroupDto> cached = groupCache.get(GROUP_CACHE_KEY, key -> loadEnabledGroups());
        return cached == null ? List.of() : cached;
    }

    /** 管理端：字典项分页/按类型查询（含停用项）。 */
    public PageResult<DictItemDto> pageItems(String dictType, int page, int size) {
        String normalizedType = normalizeOptionalType(dictType);
        int safePage = Math.max(page, 1);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        long total = sysDictMapper.countByType(normalizedType);
        if (total == 0) {
            return PageResult.empty(safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<SysDictEntity> rows = sysDictMapper.selectPage(normalizedType, offset, safeSize);
        List<DictItemDto> items = rows == null ? List.of() : rows.stream().map(DictService::toDto).toList();
        return PageResult.of(items, safePage, safeSize, total);
    }

    /** 管理端：新增字典项，写后立即失效缓存。 */
    public DictItemDto create(SaveDictRequest request) {
        SysDictEntity entity = new SysDictEntity();
        applyRequest(entity, request);
        try {
            sysDictMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "字典项已存在: " + entity.getDictType() + "/" + entity.getDictCode());
        }
        invalidateCache();
        return toDto(sysDictMapper.findById(entity.getId()));
    }

    /** 管理端：修改字典项，写后立即失效缓存。 */
    public DictItemDto update(Long id, SaveDictRequest request) {
        SysDictEntity existing = requireExists(id);
        applyRequest(existing, request);
        try {
            sysDictMapper.update(existing);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "字典项已存在: " + existing.getDictType() + "/" + existing.getDictCode());
        }
        invalidateCache();
        return toDto(sysDictMapper.findById(id));
    }

    /** 管理端：删除字典项，写后立即失效缓存。 */
    public void delete(Long id) {
        requireExists(id);
        sysDictMapper.deleteById(id);
        invalidateCache();
    }

    private SysDictEntity requireExists(Long id) {
        SysDictEntity entity = id == null ? null : sysDictMapper.findById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "字典项不存在: " + id);
        }
        return entity;
    }

    private void applyRequest(SysDictEntity entity, SaveDictRequest request) {
        entity.setDictType(request.getDictType().trim().toUpperCase(Locale.ROOT));
        entity.setDictCode(request.getDictCode().trim());
        entity.setDictLabel(request.getDictLabel().trim());
        entity.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        entity.setEnabled(request.getEnabled() == null ? 1 : request.getEnabled());
        entity.setRemark(request.getRemark() == null || request.getRemark().isBlank()
                ? null : request.getRemark().trim());
    }

    private String normalizeOptionalType(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            return null;
        }
        return dictType.trim().toUpperCase(Locale.ROOT);
    }

    private List<DictGroupDto> loadEnabledGroups() {
        List<SysDictEntity> rows = sysDictMapper.selectEnabledAll();
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Map<String, List<DictItemDto>> grouped = new LinkedHashMap<>();
        for (SysDictEntity row : rows) {
            if (row == null || row.getDictType() == null) {
                continue;
            }
            grouped.computeIfAbsent(row.getDictType(), key -> new ArrayList<>()).add(toDto(row));
        }
        List<DictGroupDto> groups = new ArrayList<>(grouped.size());
        grouped.forEach((type, items) -> groups.add(new DictGroupDto(type, List.copyOf(items))));
        return List.copyOf(groups);
    }

    private void invalidateCache() {
        groupCache.invalidateAll();
    }

    private static DictItemDto toDto(SysDictEntity entity) {
        DictItemDto dto = new DictItemDto();
        dto.setId(entity.getId());
        dto.setDictType(entity.getDictType());
        dto.setDictCode(entity.getDictCode());
        dto.setDictLabel(entity.getDictLabel());
        dto.setSortOrder(entity.getSortOrder());
        dto.setEnabled(entity.getEnabled());
        dto.setRemark(entity.getRemark());
        dto.setUpdatedAt(entity.getUpdatedAt());
        return dto;
    }
}
