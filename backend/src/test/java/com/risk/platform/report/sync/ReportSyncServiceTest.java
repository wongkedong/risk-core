package com.risk.platform.report.sync;

import com.risk.common.BizException;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import com.risk.platform.report.service.ReportConfigCodec;
import com.risk.platform.report.sync.ReportSyncDtos.ReportPortableConfigDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyRequest;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncApplyResultDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncDiffItemDto;
import com.risk.platform.report.sync.ReportSyncDtos.ReportSyncPackageDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 配置同步单测：4 类 Diff 状态、发布快照导出与选择性导入仅落工作草稿。
 */
class ReportSyncServiceTest {

    private static final String SQL_OLD = "SELECT PORT_ID, FULL_MV AS MV FROM vw_tag_val_pt_detail "
            + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate AND _sign = 1 LIMIT 100";
    private static final String SQL_NEW = "SELECT PORT_ID, FULL_MV * 100 AS MV_PCT FROM vw_tag_val_pt_detail "
            + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate AND _sign = 1 LIMIT 100";
    private static final String SQL_JOIN = "SELECT a.FULL_MV AS MV FROM vw_tag_val_pt_detail a "
            + "JOIN dwd_ast_info b ON a.SEC_ID = b.SEC_ID "
            + "WHERE a.PORT_ID IN (:portIds) AND a.VALID_DATE = :asOfDate";

    private ReportAdminMapper reportAdminMapper;
    private ReportSyncService reportSyncService;

    @BeforeEach
    void setUp() {
        reportAdminMapper = mock(ReportAdminMapper.class);
        reportSyncService = new ReportSyncService(reportAdminMapper);
    }

    @Test
    void previewClassifiesAllFourStatusesWithoutSideEffects() {
        ReportPortableConfigDto unchanged = portable("unchanged_report", "无变更台账", SQL_OLD);
        ReportPortableConfigDto changedOld = portable("changed_report", "旧名称", SQL_OLD);
        ReportPortableConfigDto changedNew = portable("changed_report", "新名称", SQL_NEW);
        ReportPortableConfigDto added = portable("new_report", "新增台账", SQL_OLD);
        ReportPortableConfigDto invalid = portable("invalid_report", "非法台账", SQL_JOIN);
        when(reportAdminMapper.findByCode("unchanged_report")).thenReturn(entityOf(unchanged));
        when(reportAdminMapper.findByCode("changed_report")).thenReturn(entityOf(changedOld));

        ReportSyncPackageDto pkg = packageOf(List.of(unchanged, changedNew, added, invalid));
        List<ReportSyncDiffItemDto> items = reportSyncService.preview(pkg);

        Map<String, ReportSyncDiffItemDto> byCode = items.stream()
                .collect(Collectors.toMap(ReportSyncDiffItemDto::reportCode, Function.identity()));
        assertEquals(4, items.size());
        assertEquals(ReportSyncStatus.UNCHANGED, byCode.get("unchanged_report").status());
        assertTrue(byCode.get("unchanged_report").fieldDiffs().isEmpty());
        ReportSyncDiffItemDto changed = byCode.get("changed_report");
        assertEquals(ReportSyncStatus.CHANGED, changed.status());
        assertFalse(changed.fieldDiffs().isEmpty());
        assertEquals(SQL_OLD, changed.oldSql());
        assertEquals(SQL_NEW, changed.newSql());
        assertEquals(ReportSyncStatus.NEW, byCode.get("new_report").status());
        assertNull(byCode.get("new_report").oldSql());
        ReportSyncDiffItemDto invalidItem = byCode.get("invalid_report");
        assertEquals(ReportSyncStatus.INVALID, invalidItem.status());
        assertTrue(invalidItem.validationErrors().stream().anyMatch(e -> e.contains("JOIN")));
        verify(reportAdminMapper, never()).insertReport(any());
        verify(reportAdminMapper, never()).updateDraft(any());
        verify(reportAdminMapper, never()).updateDryRunHash(anyString(), any(), anyString());
        verify(reportAdminMapper, never()).insertVersion(any());
    }

    @Test
    void exportPrefersPublishedSnapshotOverDraft() {
        SysReportDefEntity def = entityOf(portable("snap_report", "快照台账", SQL_NEW));
        def.setPublishedVersionNo(1);
        def.setLastDryRunHash("stale");
        SysReportVersionEntity snapshot = new SysReportVersionEntity();
        snapshot.setReportCode("snap_report");
        snapshot.setVersionNo(1);
        snapshot.setReportName("快照台账");
        snapshot.setSqlTemplate(SQL_OLD);
        snapshot.setDateMode("AS_OF_DATE");
        snapshot.setEnrichmentTypesJson("[\"PORTFOLIO_NAME\"]");
        snapshot.setFiltersJson("[]");
        snapshot.setColumnsJson("[]");
        snapshot.setMenuConfigJson(menuJson("snap_report", "快照台账"));
        snapshot.setRemark("快照备注");
        snapshot.setPublishedBy("system");
        when(reportAdminMapper.findByCode("snap_report")).thenReturn(def);
        when(reportAdminMapper.findVersion("snap_report", 1)).thenReturn(snapshot);

        ReportSyncPackageDto pkg = reportSyncService.exportConfigs(List.of("snap_report"));

        assertEquals("1.0", pkg.schemaVersion());
        assertEquals(1, pkg.reports().size());
        assertEquals(SQL_OLD, pkg.reports().get(0).sqlTemplate());
        assertEquals("PUBLISHED", pkg.reports().get(0).sourceState());
        assertEquals(List.of("PORTFOLIO_NAME"), pkg.reports().get(0).enrichmentTypes());
    }

    @Test
    void applyUpdatesDraftOnlyAndKeepsPublishedStateUntouched() {
        SysReportDefEntity existing = entityOf(portable("changed_report", "旧名称", SQL_OLD));
        existing.setStatus("PUBLISHED");
        existing.setPublishedVersionNo(2);
        existing.setLastDryRunHash("old-hash");
        when(reportAdminMapper.findByCode("changed_report")).thenReturn(existing);
        ReportPortableConfigDto incoming = portable("changed_report", "新名称", SQL_NEW);
        ReportSyncApplyRequest request = new ReportSyncApplyRequest(
                List.of("changed_report"), packageOf(List.of(incoming)));

        ReportSyncApplyResultDto result = reportSyncService.apply(request);

        assertEquals(1, result.appliedCount());
        assertEquals(0, result.createdCount());
        assertEquals(1, result.updatedCount());
        ArgumentCaptor<SysReportDefEntity> captor = ArgumentCaptor.forClass(SysReportDefEntity.class);
        verify(reportAdminMapper).updateDraft(captor.capture());
        SysReportDefEntity saved = captor.getValue();
        assertEquals(SQL_NEW, saved.getSqlTemplate());
        assertEquals("新名称", saved.getReportName());
        assertEquals("PUBLISHED", saved.getStatus());
        assertEquals(2, saved.getPublishedVersionNo());
        verify(reportAdminMapper).updateDryRunHash(eq("changed_report"), isNull(), eq("system"));
        verify(reportAdminMapper, never()).insertVersion(any());
        verify(reportAdminMapper, never()).updatePublishState(anyString(), anyString(), any(), anyString());
    }

    @Test
    void applyInsertsNewReportAsDraft() {
        when(reportAdminMapper.findByCode("new_report")).thenReturn(null);
        ReportPortableConfigDto incoming = portable("new_report", "新增台账", SQL_OLD);
        ReportSyncApplyRequest request = new ReportSyncApplyRequest(
                List.of("new_report"), packageOf(List.of(incoming)));

        ReportSyncApplyResultDto result = reportSyncService.apply(request);

        assertEquals(1, result.createdCount());
        assertEquals(0, result.updatedCount());
        ArgumentCaptor<SysReportDefEntity> captor = ArgumentCaptor.forClass(SysReportDefEntity.class);
        verify(reportAdminMapper).insertReport(captor.capture());
        SysReportDefEntity saved = captor.getValue();
        assertEquals("DRAFT", saved.getStatus());
        assertNull(saved.getPublishedVersionNo());
        assertNull(saved.getLastDryRunHash());
        assertEquals(SQL_OLD, saved.getSqlTemplate());
        verify(reportAdminMapper, never()).updateDraft(any());
    }

    @Test
    void applyWithAnyInvalidItemRollsBackWholeSelection() {
        ReportPortableConfigDto valid = portable("valid_new", "合法新增", SQL_OLD);
        ReportPortableConfigDto invalid = portable("bad_join", "非法台账", SQL_JOIN);
        ReportSyncApplyRequest request = new ReportSyncApplyRequest(
                List.of("valid_new", "bad_join"), packageOf(List.of(valid, invalid)));

        BizException ex = assertThrows(BizException.class, () -> reportSyncService.apply(request));

        assertTrue(ex.getMessage().contains("回滚"));
        assertTrue(ex.getMessage().contains("JOIN"));
        verify(reportAdminMapper, never()).insertReport(any());
        verify(reportAdminMapper, never()).updateDraft(any());
        verify(reportAdminMapper, never()).updateDryRunHash(anyString(), any(), anyString());
    }

    @Test
    void applyRejectsSelectedCodeMissingFromPackage() {
        ReportSyncApplyRequest request = new ReportSyncApplyRequest(
                List.of("missing_code"), packageOf(List.of()));
        BizException ex = assertThrows(BizException.class, () -> reportSyncService.apply(request));
        assertTrue(ex.getMessage().contains("missing_code"));
    }

    private ReportSyncPackageDto packageOf(List<ReportPortableConfigDto> reports) {
        return new ReportSyncPackageDto("1.0", "2027-01-01T00:00:00Z", reports);
    }

    private ReportPortableConfigDto portable(String code, String name, String sql) {
        List<ReportFilterDef> filters = List.of(new ReportFilterDef(
                "secKeyword", "证券代码", "TEXT", null, false, ""));
        List<ReportColumnDef> columns = List.of(new ReportColumnDef(
                "PORT_ID", "组合代码", "TEXT", 0, null, true));
        return new ReportPortableConfigDto(code, name, sql, "AS_OF_DATE",
                List.of("PORTFOLIO_NAME", "ASSET_BASIC"), filters, columns,
                menu(code, name), "备注", "PUBLISHED");
    }

    private SysReportDefEntity entityOf(ReportPortableConfigDto portable) {
        SysReportDefEntity entity = new SysReportDefEntity();
        entity.setReportCode(portable.reportCode());
        entity.setReportName(portable.reportName());
        entity.setSqlTemplate(portable.sqlTemplate());
        entity.setDateMode(portable.dateMode());
        entity.setEnrichmentTypesJson(ReportConfigCodec.write(portable.enrichmentTypes()));
        entity.setFiltersJson(ReportConfigCodec.write(portable.filters()));
        entity.setColumnsJson(ReportConfigCodec.write(portable.columns()));
        entity.setMenuConfigJson(ReportConfigCodec.write(portable.menuConfig()));
        entity.setRemark(portable.remark());
        entity.setStatus("PUBLISHED");
        entity.setPublishedVersionNo(1);
        return entity;
    }

    private String menuJson(String code, String name) {
        return ReportConfigCodec.write(menu(code, name));
    }

    private ReportMenuConfig menu(String code, String name) {
        return new ReportMenuConfig("report:" + code, name, "SQL_REPORT", "INVESTMENT_ANALYSIS",
                "ledger-reports", "/reports/" + code, "portfolio-date",
                "menu:report:" + code, 10);
    }
}
