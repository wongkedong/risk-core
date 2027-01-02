package com.risk.platform.report.service;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.report.dto.AdminReportDto;
import com.risk.platform.report.dto.AdminReportDto.ReportVersionDto;
import com.risk.platform.report.dto.AdminReportDto.SaveReportDraftRequest;
import com.risk.platform.report.dto.ReportConfigModels.DryRunResultDto;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.exec.ReportPublishedCache;
import com.risk.platform.report.linter.CkSqlLinter;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 管理端台账服务：草稿 CRUD、试运行校验、发布快照、下线与版本回滚事务编排。
 */
@Service
public class ReportAdminService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String SYSTEM_USER = "system";

    private final ReportAdminMapper reportAdminMapper;
    private final ReportDryRunExecutor dryRunExecutor;
    private final ReportPublishedCache reportPublishedCache;

    public ReportAdminService(ReportAdminMapper reportAdminMapper,
                              ReportDryRunExecutor dryRunExecutor,
                              ReportPublishedCache reportPublishedCache) {
        this.reportAdminMapper = reportAdminMapper;
        this.dryRunExecutor = dryRunExecutor;
        this.reportPublishedCache = reportPublishedCache;
    }

    public List<AdminReportDto> listReports() {
        List<SysReportDefEntity> rows = reportAdminMapper.listReports();
        return rows == null ? List.of() : rows.stream().map(this::toDto).toList();
    }

    public AdminReportDto getReport(String reportCode) {
        return toDto(requireReport(reportCode));
    }

    @Transactional
    public AdminReportDto createReport(SaveReportDraftRequest request) {
        requireRequest(request);
        String reportCode = ReportDraftNormalizer.requireText(request.reportCode(), "reportCode 不能为空");
        if (!reportCode.matches("^[a-z][a-z0-9_]{1,63}$")) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "reportCode 仅允许小写字母开头的字母数字下划线，长度 2-64");
        }
        if (reportAdminMapper.findByCode(reportCode) != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "台账编码已存在: " + reportCode);
        }
        SysReportDefEntity entity = new SysReportDefEntity();
        entity.setReportCode(reportCode);
        applyRequest(entity, request);
        entity.setStatus(STATUS_DRAFT);
        entity.setPublishedVersionNo(null);
        entity.setLastDryRunHash(null);
        entity.setUpdatedBy(currentUsername());
        try {
            reportAdminMapper.insertReport(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "台账编码已存在: " + reportCode);
        }
        return toDto(entity);
    }

    @Transactional
    public AdminReportDto updateReport(String reportCode, SaveReportDraftRequest request) {
        requireRequest(request);
        SysReportDefEntity entity = requireReport(reportCode);
        if (request.reportCode() != null && !request.reportCode().isBlank()
                && !reportCode.equals(request.reportCode().trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "reportCode 与路径不一致，禁止修改台账编码");
        }
        String oldSql = entity.getSqlTemplate();
        applyRequest(entity, request);
        boolean sqlChanged = !Objects.equals(oldSql, entity.getSqlTemplate());
        if (sqlChanged) {
            entity.setLastDryRunHash(null);
        }
        String user = currentUsername();
        entity.setUpdatedBy(user);
        reportAdminMapper.updateDraft(entity);
        if (sqlChanged) {
            reportAdminMapper.updateDryRunHash(reportCode, null, user);
        }
        return toDto(entity);
    }

    @Transactional
    public void deleteReport(String reportCode) {
        SysReportDefEntity entity = requireReport(reportCode);
        if (entity.getPublishedVersionNo() != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "已发布台账需先下线后才能删除: " + reportCode);
        }
        reportAdminMapper.deleteVersions(reportCode);
        reportAdminMapper.deleteReport(reportCode);
    }

    @Transactional
    public DryRunResultDto dryRun(String reportCode) {
        SysReportDefEntity entity = requireReport(reportCode);
        ReportDateMode dateMode = validateStoredConfig(entity);
        DryRunResultDto result = dryRunExecutor.execute(entity.getSqlTemplate(), dateMode);
        String hash = ReportConfigCodec.sha256(entity.getSqlTemplate());
        String user = currentUsername();
        reportAdminMapper.updateDryRunHash(reportCode, hash, user);
        entity.setLastDryRunHash(hash);
        entity.setUpdatedBy(user);
        return result;
    }

    @Transactional
    public AdminReportDto publish(String reportCode) {
        SysReportDefEntity entity = requireReport(reportCode);
        validateStoredConfig(entity);
        String hash = ReportConfigCodec.sha256(entity.getSqlTemplate());
        if (!hash.equals(entity.getLastDryRunHash())) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "SQL 已变更，请先执行试运行校验通过后再发布");
        }
        Integer maxVersion = reportAdminMapper.findMaxVersionNo(reportCode);
        int nextVersion = maxVersion == null ? 1 : maxVersion + 1;
        String user = currentUsername();
        reportAdminMapper.insertVersion(toVersionEntity(entity, nextVersion, user));
        reportAdminMapper.updatePublishState(reportCode, STATUS_PUBLISHED, nextVersion, user);
        reportPublishedCache.refresh();
        entity.setStatus(STATUS_PUBLISHED);
        entity.setPublishedVersionNo(nextVersion);
        entity.setUpdatedBy(user);
        return toDto(entity);
    }

    @Transactional
    public AdminReportDto disable(String reportCode) {
        SysReportDefEntity entity = requireReport(reportCode);
        String user = currentUsername();
        reportAdminMapper.updatePublishState(reportCode, STATUS_DISABLED, null, user);
        reportPublishedCache.refresh();
        entity.setStatus(STATUS_DISABLED);
        entity.setPublishedVersionNo(null);
        entity.setUpdatedBy(user);
        return toDto(entity);
    }

    public List<ReportVersionDto> listVersions(String reportCode) {
        requireReport(reportCode);
        List<SysReportVersionEntity> rows = reportAdminMapper.listVersions(reportCode);
        return rows == null ? List.of() : rows.stream().map(this::toVersionDto).toList();
    }

    @Transactional
    public AdminReportDto rollback(String reportCode, int versionNo) {
        SysReportDefEntity entity = requireReport(reportCode);
        SysReportVersionEntity snapshot = reportAdminMapper.findVersion(reportCode, versionNo);
        if (snapshot == null) {
            throw new BizException(ErrorCode.NOT_FOUND,
                    "版本快照不存在: " + reportCode + " v" + versionNo);
        }
        entity.setReportName(snapshot.getReportName());
        entity.setSqlTemplate(snapshot.getSqlTemplate());
        entity.setDateMode(snapshot.getDateMode());
        entity.setEnrichmentTypesJson(snapshot.getEnrichmentTypesJson());
        entity.setFiltersJson(snapshot.getFiltersJson());
        entity.setColumnsJson(snapshot.getColumnsJson());
        entity.setMenuConfigJson(snapshot.getMenuConfigJson());
        entity.setRemark(snapshot.getRemark());
        String hash = ReportConfigCodec.sha256(snapshot.getSqlTemplate());
        String user = currentUsername();
        entity.setLastDryRunHash(hash);
        entity.setUpdatedBy(user);
        reportAdminMapper.updateDraft(entity);
        reportAdminMapper.updateDryRunHash(reportCode, hash, user);
        reportAdminMapper.updatePublishState(reportCode, STATUS_PUBLISHED, versionNo, user);
        reportPublishedCache.refresh();
        entity.setStatus(STATUS_PUBLISHED);
        entity.setPublishedVersionNo(versionNo);
        return toDto(entity);
    }

    /** 校验并规整菜单挂载配置（供后续配置同步预检复用）。 */
    public static ReportMenuConfig validateAndNormalizeMenuConfig(String reportCode,
                                                                  String reportName,
                                                                  ReportMenuConfig raw) {
        return ReportDraftNormalizer.normalizeMenuConfig(reportCode, reportName, raw);
    }

    private void applyRequest(SysReportDefEntity entity, SaveReportDraftRequest request) {
        String reportName = ReportDraftNormalizer.requireText(request.reportName(), "reportName 不能为空");
        String sqlTemplate = ReportDraftNormalizer.requireText(request.sqlTemplate(), "sqlTemplate 不能为空");
        ReportDateMode dateMode = ReportDateMode.fromValue(request.dateMode());
        CkSqlLinter.assertValid(sqlTemplate, dateMode);
        ReportMenuConfig menuConfig = ReportDraftNormalizer.normalizeMenuConfig(
                entity.getReportCode(), reportName, request.menuConfig());
        entity.setReportName(reportName);
        entity.setSqlTemplate(sqlTemplate);
        entity.setDateMode(dateMode.name());
        entity.setEnrichmentTypesJson(ReportConfigCodec.write(
                ReportDraftNormalizer.normalizeEnrichments(request.enrichmentTypes())));
        entity.setFiltersJson(ReportConfigCodec.write(
                ReportDraftNormalizer.normalizeFilters(request.filters())));
        entity.setColumnsJson(ReportConfigCodec.write(
                ReportDraftNormalizer.normalizeColumns(request.columns())));
        entity.setMenuConfigJson(ReportConfigCodec.write(menuConfig));
        entity.setRemark(ReportDraftNormalizer.isBlank(request.remark())
                ? null : request.remark().trim());
    }

    private ReportDateMode validateStoredConfig(SysReportDefEntity entity) {
        ReportDateMode dateMode = ReportDateMode.fromValue(entity.getDateMode());
        CkSqlLinter.assertValid(entity.getSqlTemplate(), dateMode);
        ReportMenuConfig stored = ReportConfigCodec.parseMenuConfig(entity.getMenuConfigJson());
        ReportDraftNormalizer.normalizeMenuConfig(
                entity.getReportCode(), entity.getReportName(), stored);
        return dateMode;
    }

    private void requireRequest(SaveReportDraftRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
    }

    private SysReportDefEntity requireReport(String reportCode) {
        SysReportDefEntity entity = ReportDraftNormalizer.isBlank(reportCode)
                ? null : reportAdminMapper.findByCode(reportCode);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "台账不存在: " + reportCode);
        }
        return entity;
    }

    private SysReportVersionEntity toVersionEntity(SysReportDefEntity entity, int versionNo, String user) {
        SysReportVersionEntity version = new SysReportVersionEntity();
        version.setReportCode(entity.getReportCode());
        version.setVersionNo(versionNo);
        version.setReportName(entity.getReportName());
        version.setSqlTemplate(entity.getSqlTemplate());
        version.setDateMode(entity.getDateMode());
        version.setEnrichmentTypesJson(entity.getEnrichmentTypesJson());
        version.setFiltersJson(entity.getFiltersJson());
        version.setColumnsJson(entity.getColumnsJson());
        version.setMenuConfigJson(entity.getMenuConfigJson());
        version.setRemark(entity.getRemark());
        version.setPublishedBy(user);
        version.setPublishedAt(LocalDateTime.now());
        return version;
    }

    private AdminReportDto toDto(SysReportDefEntity entity) {
        return new AdminReportDto(entity.getReportCode(), entity.getReportName(),
                entity.getSqlTemplate(), ReportDateMode.fromValue(entity.getDateMode()),
                ReportConfigCodec.parseEnrichmentTypes(entity.getEnrichmentTypesJson()),
                ReportConfigCodec.parseFilters(entity.getFiltersJson()),
                ReportConfigCodec.parseColumns(entity.getColumnsJson()),
                ReportConfigCodec.parseMenuConfig(entity.getMenuConfigJson()),
                entity.getStatus(), entity.getPublishedVersionNo(), entity.getLastDryRunHash(),
                entity.getRemark(), entity.getUpdatedBy(), entity.getUpdatedAt());
    }

    private ReportVersionDto toVersionDto(SysReportVersionEntity entity) {
        return new ReportVersionDto(entity.getVersionNo(), entity.getReportCode(),
                entity.getReportName(), entity.getSqlTemplate(),
                ReportDateMode.fromValue(entity.getDateMode()),
                ReportConfigCodec.parseEnrichmentTypes(entity.getEnrichmentTypesJson()),
                ReportConfigCodec.parseFilters(entity.getFiltersJson()),
                ReportConfigCodec.parseColumns(entity.getColumnsJson()),
                ReportConfigCodec.parseMenuConfig(entity.getMenuConfigJson()),
                entity.getRemark(), entity.getPublishedBy(), entity.getPublishedAt());
    }

    private String currentUsername() {
        UserPrincipal user = RequestContext.get();
        return user == null || ReportDraftNormalizer.isBlank(user.username())
                ? SYSTEM_USER : user.username();
    }
}
