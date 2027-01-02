package com.risk.platform.metric.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.AdminMetricDto;
import com.risk.platform.metric.dto.CkColumnInfoDto;
import com.risk.platform.metric.dto.CkTableInfoDto;
import com.risk.platform.metric.dto.MetricModuleAssignmentDto;
import com.risk.platform.metric.dto.SaveAdminMetricRequest;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.mapper.mysql.MetricAdminMapper;
import com.risk.platform.metric.projector.CkColumnValidator;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.RegisteredCkTable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端指标服务：CK 表/列探查、指标全生命周期 CRUD、粒度与模块分配强校验、写后自动热刷新。
 */
@Service
public class MetricAdminService {

    private static final String KIND_DIRECT_COLUMN = "DIRECT_COLUMN";
    private static final String KIND_COMPUTED = "COMPUTED";
    private static final Set<String> VALUE_TYPES = Set.of("DECIMAL", "TEXT", "DATE");

    private final MetricAdminMapper adminMapper;
    private final MetricTemplateService metricTemplateService;
    private final CkColumnValidator columnValidator;
    private final CkMetricProjector ckMetricProjector;

    public MetricAdminService(MetricAdminMapper adminMapper,
                              MetricTemplateService metricTemplateService,
                              CkColumnValidator columnValidator,
                              CkMetricProjector ckMetricProjector) {
        this.adminMapper = adminMapper;
        this.metricTemplateService = metricTemplateService;
        this.columnValidator = columnValidator;
        this.ckMetricProjector = ckMetricProjector;
    }

    public List<CkTableInfoDto> listCkTables() {
        return List.of(RegisteredCkTable.values()).stream()
                .map(CkTableInfoDto::of)
                .toList();
    }

    public List<CkColumnInfoDto> listTableColumns(String tableName) {
        RegisteredCkTable table = RegisteredCkTable.fromTableName(tableName);
        List<CkColumnInfoDto> columns = ckMetricProjector.listTableColumns(table);
        Set<String> registered = new HashSet<>(adminMapper.listRegisteredColumns(table.tableName()));
        return columns.stream()
                .map(column -> column.withRegistered(
                        registered.contains(column.columnName().toUpperCase(Locale.ROOT))))
                .toList();
    }

    public List<AdminMetricDto> listAdminMetrics() {
        Map<String, List<String>> moduleMap = adminMapper.listModuleAssignments().stream()
                .collect(Collectors.groupingBy(MetricModuleAssignmentDto::getMetricCode,
                        Collectors.mapping(MetricModuleAssignmentDto::getModuleKey, Collectors.toList())));
        List<MetaMetricEntity> rows = adminMapper.listAllMetrics();
        return rows == null ? List.of() : rows.stream()
                .map(row -> toDto(row, moduleMap.getOrDefault(row.getMetricCode(), List.of())))
                .toList();
    }

    public AdminMetricDto createMetric(SaveAdminMetricRequest request) {
        requireRequest(request);
        if (adminMapper.findByCode(request.getMetricCode()) != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "指标编码已存在: " + request.getMetricCode());
        }
        List<String> moduleKeys = validateModuleKeys(request);
        MetaMetricEntity entity = toEntity(request);
        try {
            adminMapper.insertMetric(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "指标编码已存在: " + request.getMetricCode());
        }
        for (String moduleKey : moduleKeys) {
            adminMapper.insertModuleAssignment(moduleKey, entity.getMetricCode());
        }
        refreshCatalog();
        return toDto(entity, moduleKeys);
    }

    public AdminMetricDto updateMetric(String metricCode, SaveAdminMetricRequest request) {
        requireRequest(request);
        MetaMetricEntity existing = requireMetric(metricCode);
        if (request.getMetricCode() != null && !request.getMetricCode().equals(metricCode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "metricCode 与路径不一致，禁止修改指标编码");
        }
        List<String> moduleKeys = validateModuleKeys(request);
        MetaMetricEntity entity = toEntity(request);
        entity.setMetricCode(metricCode);
        adminMapper.updateMetric(entity);
        adminMapper.deleteModuleAssignments(metricCode);
        for (String moduleKey : moduleKeys) {
            adminMapper.insertModuleAssignment(moduleKey, metricCode);
        }
        refreshCatalog();
        return toDto(entity, moduleKeys);
    }

    public void deleteMetric(String metricCode) {
        requireMetric(metricCode);
        if (adminMapper.countSystemTemplateUsage(metricCode) > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "指标正被 SYSTEM 预置模板引用，请先从系统模板移除: " + metricCode);
        }
        adminMapper.deleteModuleAssignments(metricCode);
        adminMapper.deleteMetric(metricCode);
        refreshCatalog();
    }

    private MetaMetricEntity requireMetric(String metricCode) {
        MetaMetricEntity entity = metricCode == null ? null : adminMapper.findByCode(metricCode);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "指标不存在: " + metricCode);
        }
        return entity;
    }

    private void requireRequest(SaveAdminMetricRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
    }

    private List<String> validateModuleKeys(SaveAdminMetricRequest request) {
        String grain = resolveGrain(request);
        List<String> rawKeys = request.getModuleKeys() == null ? List.of() : request.getModuleKeys();
        Set<String> normalized = new LinkedHashSet<>();
        for (String rawKey : rawKeys) {
            String moduleKey = rawKey == null ? "" : rawKey.trim();
            if (moduleKey.isEmpty()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "moduleKeys 不能包含空值");
            }
            if (!MetricGrainPolicy.isKnownModule(moduleKey)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "未授权的模块标识: " + moduleKey);
            }
            if (!MetricGrainPolicy.isAllowedForModule(moduleKey, grain)) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "指标粒度 " + grain + " 不适用于模块 " + moduleKey);
            }
            normalized.add(moduleKey);
        }
        return List.copyOf(normalized);
    }

    private String resolveGrain(SaveAdminMetricRequest request) {
        String kind = resolveKind(request);
        if (KIND_COMPUTED.equals(kind)) {
            return MetricGrainPolicy.normalize(request.getEntityGrain());
        }
        RegisteredCkTable table = RegisteredCkTable.fromTableName(request.getSourceTable());
        String grain = MetricGrainPolicy.normalize(request.getEntityGrain());
        if (!table.entityGrain().equals(grain)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "entityGrain(" + grain + ") 与来源表锁定粒度(" + table.entityGrain() + ")不一致");
        }
        return grain;
    }

    private MetaMetricEntity toEntity(SaveAdminMetricRequest request) {
        String kind = resolveKind(request);
        MetaMetricEntity entity = new MetaMetricEntity();
        entity.setMetricCode(request.getMetricCode().trim());
        entity.setMetricName(request.getMetricName().trim());
        entity.setCategoryCode(request.getCategoryCode().trim());
        entity.setCategoryName(request.getCategoryName().trim());
        entity.setSourceGroup(request.getSourceGroup().trim());
        entity.setMetricKind(kind);
        entity.setValueType(request.getValueType() == null ? "DECIMAL" : request.getValueType());
        entity.setEntityGrain(MetricGrainPolicy.normalize(request.getEntityGrain()));
        entity.setDictType(normalizeNullable(request.getDictType()));
        entity.setFormatType(request.getFormatType().trim());
        entity.setDecimalPlaces(request.getDecimalPlaces() == null ? 2 : request.getDecimalPlaces());
        entity.setUnit(request.getUnit() == null ? "" : request.getUnit().trim());
        entity.setTrendCapable(request.getTrendCapable() == null ? 0 : request.getTrendCapable());
        entity.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        if (KIND_COMPUTED.equals(kind)) {
            entity.setSourceTable("");
            entity.setSourceColumn("");
            return entity;
        }
        RegisteredCkTable table = RegisteredCkTable.fromTableName(request.getSourceTable());
        requireColumn(request.getSourceColumn());
        if (!columnValidator.hasColumn(table, request.getSourceColumn().trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "物理列不存在或未授权: " + table.tableName() + "." + request.getSourceColumn());
        }
        entity.setSourceTable(table.tableName());
        entity.setSourceColumn(request.getSourceColumn().trim());
        return entity;
    }

    private void requireColumn(String sourceColumn) {
        if (sourceColumn == null || sourceColumn.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "DIRECT_COLUMN 指标必须指定 sourceColumn");
        }
        columnValidator.assertSafeColumn(sourceColumn.trim());
    }

    private String resolveKind(SaveAdminMetricRequest request) {
        String kind = request.getMetricKind() == null || request.getMetricKind().isBlank()
                ? KIND_DIRECT_COLUMN : request.getMetricKind().trim().toUpperCase(Locale.ROOT);
        if (!KIND_DIRECT_COLUMN.equals(kind) && !KIND_COMPUTED.equals(kind)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "metricKind 仅允许 DIRECT_COLUMN 或 COMPUTED");
        }
        return kind;
    }

    private String normalizeNullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void refreshCatalog() {
        metricTemplateService.refreshCatalog();
    }

    private AdminMetricDto toDto(MetaMetricEntity entity, List<String> moduleKeys) {
        return new AdminMetricDto(entity.getMetricCode(), entity.getMetricName(),
                entity.getCategoryCode(), entity.getCategoryName(), entity.getSourceGroup(),
                entity.getMetricKind(), entity.getSourceTable(), entity.getSourceColumn(),
                entity.getValueType(), entity.getEntityGrain(), entity.getDictType(),
                entity.getFormatType(), entity.getDecimalPlaces(), entity.getUnit(),
                entity.getTrendCapable(), entity.getDescription(), entity.getStatus(),
                List.copyOf(moduleKeys));
    }
}
