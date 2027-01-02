package com.risk.platform.report.sync;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import com.risk.platform.report.service.ReportConfigCodec;
import com.risk.platform.report.service.ReportDraftNormalizer;
import com.risk.platform.report.sync.ReportPortableValidator.PreparedPortable;
import com.risk.platform.report.sync.ReportSyncDtos.ReportPortableConfigDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyRequest;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyResultDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncDiffItemDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncPackageDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 台账 JSON 配置同步服务：多选导出、目标环境无副作用预检 Diff 与事务性选择性导入草稿。
 */
@Service
public class ReportSyncService {

    public static final String SCHEMA_VERSION = "1.0";
    private static final String STATUS_DRAFT = "DRAFT";

    private final ReportAdminMapper reportAdminMapper;
    private final ReportDiffCalculator diffCalculator = new ReportDiffCalculator();
    private final ReportPortableValidator portableValidator = new ReportPortableValidator();

    public ReportSyncService(ReportAdminMapper reportAdminMapper) {
        this.reportAdminMapper = reportAdminMapper;
    }

    public ReportSyncPackageDto exportConfigs(List<String> reportCodes) {
        if (reportCodes == null || reportCodes.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个台账");
        }
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        for (String code : reportCodes) {
            if (code != null && !code.isBlank()) {
                codes.add(code.trim());
            }
        }
        if (codes.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少选择一个台账");
        }
        List<ReportPortableConfigDto> configs = new ArrayList<>();
        for (String code : codes) {
            SysReportDefEntity def = reportAdminMapper.findByCode(code);
            if (def == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "台账不存在: " + code);
            }
            if (def.getPublishedVersionNo() != null) {
                SysReportVersionEntity snapshot =
                        reportAdminMapper.findVersion(code, def.getPublishedVersionNo());
                if (snapshot != null) {
                    configs.add(fromVersion(snapshot));
                    continue;
                }
            }
            configs.add(fromDef(def));
        }
        return new ReportSyncPackageDto(SCHEMA_VERSION, Instant.now().toString(), List.copyOf(configs));
    }

    public List<ReportSyncDiffItemDto> preview(ReportSyncPackageDto reportPackage) {
        validatePackage(reportPackage);
        List<ReportPortableConfigDto> reports =
                reportPackage.reports() == null ? List.of() : reportPackage.reports();
        List<ReportSyncDiffItemDto> items = new ArrayList<>();
        for (ReportPortableConfigDto portable : reports) {
            if (portable == null) {
                items.add(new ReportSyncDiffItemDto(null, null, ReportSyncStatus.INVALID,
                        List.of("配置项不能为空"), List.of(), null, null));
                continue;
            }
            List<String> errors = new ArrayList<>();
            PreparedPortable prepared = portableValidator.prepare(portable, errors);
            SysReportDefEntity existing = isValidCode(portable.reportCode())
                    ? reportAdminMapper.findByCode(portable.reportCode().trim()) : null;
            List<ReportSyncDtos.ReportFieldDiffDto> diffs = existing == null
                    ? List.of() : diffCalculator.diff(existing, portable);
            String oldSql = existing == null ? null : existing.getSqlTemplate();
            String newSql = portable.sqlTemplate();
            ReportSyncStatus status;
            if (!errors.isEmpty()) {
                status = ReportSyncStatus.INVALID;
            } else if (existing == null) {
                status = ReportSyncStatus.NEW;
            } else if (!diffs.isEmpty() || !Objects.equals(oldSql, newSql)) {
                status = ReportSyncStatus.CHANGED;
            } else {
                status = ReportSyncStatus.UNCHANGED;
            }
            String reportName = prepared.reportName() != null ? prepared.reportName()
                    : (existing != null ? existing.getReportName() : portable.reportName());
            items.add(new ReportSyncDiffItemDto(portable.reportCode(), reportName, status,
                    List.copyOf(errors), diffs, oldSql, newSql));
        }
        return List.copyOf(items);
    }

    @Transactional
    public ReportSyncApplyResultDto apply(ReportSyncApplyRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
        validatePackage(request.reportPackage());
        List<String> selected = normalizeSelected(request.selectedReportCodes());
        Map<String, ReportPortableConfigDto> byCode = new LinkedHashMap<>();
        List<ReportPortableConfigDto> reports = request.reportPackage().reports() == null
                ? List.of() : request.reportPackage().reports();
        for (ReportPortableConfigDto portable : reports) {
            if (portable != null && !ReportDraftNormalizer.isBlank(portable.reportCode())) {
                byCode.putIfAbsent(portable.reportCode().trim(), portable);
            }
        }
        List<PreparedPortable> preparedList = new ArrayList<>();
        for (String code : selected) {
            ReportPortableConfigDto portable = byCode.get(code);
            if (portable == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "配置包中不存在选中的台账: " + code);
            }
            List<String> errors = new ArrayList<>();
            PreparedPortable prepared = portableValidator.prepare(portable, errors);
            if (!errors.isEmpty()) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "台账校验失败，整批导入已回滚: " + code + " - " + errors.get(0));
            }
            preparedList.add(prepared);
        }
        String user = currentUsername();
        int created = 0;
        int updated = 0;
        List<String> appliedCodes = new ArrayList<>();
        for (PreparedPortable prepared : preparedList) {
            SysReportDefEntity existing = reportAdminMapper.findByCode(prepared.reportCode());
            if (existing == null) {
                SysReportDefEntity entity = new SysReportDefEntity();
                entity.setReportCode(prepared.reportCode());
                fillDraft(entity, prepared);
                entity.setStatus(STATUS_DRAFT);
                entity.setPublishedVersionNo(null);
                entity.setLastDryRunHash(null);
                entity.setUpdatedBy(user);
                reportAdminMapper.insertReport(entity);
                created++;
            } else {
                fillDraft(existing, prepared);
                existing.setUpdatedBy(user);
                reportAdminMapper.updateDraft(existing);
                reportAdminMapper.updateDryRunHash(prepared.reportCode(), null, user);
                updated++;
            }
            appliedCodes.add(prepared.reportCode());
        }
        return new ReportSyncApplyResultDto(appliedCodes.size(), created, updated,
                List.copyOf(appliedCodes));
    }

    private void validatePackage(ReportSyncPackageDto reportPackage) {
        if (reportPackage == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "配置包不能为空");
        }
        if (!SCHEMA_VERSION.equals(reportPackage.schemaVersion())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "配置包 schemaVersion 必须为 1.0");
        }
    }

    private List<String> normalizeSelected(List<String> selected) {
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        if (selected != null) {
            for (String code : selected) {
                if (code != null && !code.isBlank()) {
                    codes.add(code.trim());
                }
            }
        }
        if (codes.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择要导入的台账");
        }
        return List.copyOf(codes);
    }

    private void fillDraft(SysReportDefEntity entity, PreparedPortable prepared) {
        entity.setReportName(prepared.reportName());
        entity.setSqlTemplate(prepared.sqlTemplate());
        entity.setDateMode(prepared.dateMode().name());
        entity.setEnrichmentTypesJson(ReportConfigCodec.write(prepared.enrichmentTypes()));
        entity.setFiltersJson(ReportConfigCodec.write(prepared.filters()));
        entity.setColumnsJson(ReportConfigCodec.write(prepared.columns()));
        entity.setMenuConfigJson(ReportConfigCodec.write(prepared.menuConfig()));
        entity.setRemark(prepared.remark());
    }

    private ReportPortableConfigDto fromDef(SysReportDefEntity def) {
        return new ReportPortableConfigDto(def.getReportCode(), def.getReportName(),
                def.getSqlTemplate(), def.getDateMode(),
                enrichmentNames(def.getEnrichmentTypesJson()),
                ReportConfigCodec.parseFilters(def.getFiltersJson()),
                ReportConfigCodec.parseColumns(def.getColumnsJson()),
                ReportConfigCodec.parseMenuConfig(def.getMenuConfigJson()),
                def.getRemark(), "DRAFT");
    }

    private ReportPortableConfigDto fromVersion(SysReportVersionEntity version) {
        return new ReportPortableConfigDto(version.getReportCode(), version.getReportName(),
                version.getSqlTemplate(), version.getDateMode(),
                enrichmentNames(version.getEnrichmentTypesJson()),
                ReportConfigCodec.parseFilters(version.getFiltersJson()),
                ReportConfigCodec.parseColumns(version.getColumnsJson()),
                ReportConfigCodec.parseMenuConfig(version.getMenuConfigJson()),
                version.getRemark(), "PUBLISHED");
    }

    private List<String> enrichmentNames(String json) {
        return ReportConfigCodec.parseEnrichmentTypes(json).stream().map(Enum::name).toList();
    }

    private boolean isValidCode(String code) {
        return !ReportDraftNormalizer.isBlank(code);
    }

    private String currentUsername() {
        UserPrincipal user = RequestContext.get();
        return user == null || ReportDraftNormalizer.isBlank(user.username())
                ? "system" : user.username();
    }
}
