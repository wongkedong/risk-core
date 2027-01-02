package com.risk.platform.report;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.report.dto.AdminReportDto;
import com.risk.platform.report.dto.AdminReportDto.SaveReportDraftRequest;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.exec.ReportPublishedCache;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import com.risk.platform.report.service.ReportAdminService;
import com.risk.platform.report.service.ReportConfigCodec;
import com.risk.platform.report.service.ReportDryRunExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ReportAdminService 单测：未试运行禁发布、双态隔离与一键回滚。
 */
class ReportAdminServiceTest {

    private static final String CODE = "holding_valuation_ledger";
    private static final String OLD_SQL = "SELECT PORT_ID, FULL_MV AS MV FROM vw_tag_val_pt_detail "
            + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate LIMIT 100";
    private static final String NEW_SQL = "SELECT PORT_ID, FULL_MV * 100 AS MV_PCT FROM vw_tag_val_pt_detail "
            + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate LIMIT 100";
    private static final String MENU_JSON = ReportConfigCodec.write(new ReportMenuConfig(
            "report:holding_valuation_ledger", "持仓估值核对台账", "SQL_REPORT",
            "INVESTMENT_ANALYSIS", "ledger-reports", "/reports/holding_valuation_ledger",
            "portfolio-date", "menu:report:holding_valuation_ledger", 10));

    private ReportAdminMapper reportAdminMapper;
    private ReportDryRunExecutor dryRunExecutor;
    private ReportPublishedCache reportPublishedCache;
    private ReportAdminService reportAdminService;

    @BeforeEach
    void setUp() {
        reportAdminMapper = mock(ReportAdminMapper.class);
        dryRunExecutor = mock(ReportDryRunExecutor.class);
        reportPublishedCache = mock(ReportPublishedCache.class);
        reportAdminService = new ReportAdminService(
                reportAdminMapper, dryRunExecutor, reportPublishedCache);
    }

    @Test
    void publishRejectedBeforeDryRunPasses() {
        SysReportDefEntity entity = baseEntity();
        entity.setStatus("DRAFT");
        entity.setPublishedVersionNo(null);
        entity.setLastDryRunHash(null);
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);

        BizException ex = assertThrows(BizException.class,
                () -> reportAdminService.publish(CODE));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("试运行"));
        verify(reportAdminMapper, never()).insertVersion(any());
        verify(reportAdminMapper, never()).updatePublishState(anyString(), anyString(), any(), anyString());
    }

    @Test
    void publishRejectedWhenSqlChangedAfterDryRun() {
        SysReportDefEntity entity = baseEntity();
        entity.setLastDryRunHash("stale-hash");
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);

        BizException ex = assertThrows(BizException.class,
                () -> reportAdminService.publish(CODE));
        assertTrue(ex.getMessage().contains("SQL 已变更"));
        verify(reportAdminMapper, never()).insertVersion(any());
    }

    @Test
    void draftUpdateKeepsPublishedSnapshotUntouched() {
        SysReportDefEntity entity = baseEntity();
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);
        SaveReportDraftRequest request = new SaveReportDraftRequest(CODE, "持仓估值核对台账",
                NEW_SQL, "AS_OF_DATE", List.of(), List.of(), List.of(), null, "草稿修改");

        AdminReportDto dto = reportAdminService.updateReport(CODE, request);

        ArgumentCaptor<SysReportDefEntity> captor = ArgumentCaptor.forClass(SysReportDefEntity.class);
        verify(reportAdminMapper).updateDraft(captor.capture());
        assertEquals(NEW_SQL, captor.getValue().getSqlTemplate());
        assertEquals("PUBLISHED", captor.getValue().getStatus());
        assertEquals(1, captor.getValue().getPublishedVersionNo());
        verify(reportAdminMapper).updateDryRunHash(eq(CODE), isNull(), eq("system"));
        verify(reportAdminMapper, never()).insertVersion(any());
        verify(reportAdminMapper, never()).updatePublishState(anyString(), anyString(), any(), anyString());
        assertEquals(NEW_SQL, dto.sqlTemplate());
        assertEquals(1, dto.publishedVersionNo());
    }

    @Test
    void rollbackRestoresDraftAndPublishedPointerTogether() {
        SysReportDefEntity entity = baseEntity();
        entity.setReportName("草稿名称");
        entity.setSqlTemplate(NEW_SQL);
        entity.setStatus("PUBLISHED");
        entity.setPublishedVersionNo(2);
        entity.setRemark("草稿备注");
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);
        SysReportVersionEntity snapshot = versionEntity();
        when(reportAdminMapper.findVersion(CODE, 1)).thenReturn(snapshot);

        AdminReportDto dto = reportAdminService.rollback(CODE, 1);

        ArgumentCaptor<SysReportDefEntity> captor = ArgumentCaptor.forClass(SysReportDefEntity.class);
        verify(reportAdminMapper).updateDraft(captor.capture());
        assertEquals(OLD_SQL, captor.getValue().getSqlTemplate());
        assertEquals("持仓估值核对台账", captor.getValue().getReportName());
        assertEquals("快照备注", captor.getValue().getRemark());
        String expectedHash = ReportConfigCodec.sha256(OLD_SQL);
        verify(reportAdminMapper).updateDryRunHash(CODE, expectedHash, "system");
        verify(reportAdminMapper).updatePublishState(CODE, "PUBLISHED", 1, "system");
        verify(reportPublishedCache).refresh();
        assertEquals(OLD_SQL, dto.sqlTemplate());
        assertEquals(1, dto.publishedVersionNo());
        assertEquals("PUBLISHED", dto.status());
        assertEquals(expectedHash, dto.lastDryRunHash());
    }

    @Test
    void publishAfterDryRunCreatesNextImmutableSnapshot() {
        SysReportDefEntity entity = baseEntity();
        entity.setLastDryRunHash(ReportConfigCodec.sha256(OLD_SQL));
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);
        when(reportAdminMapper.findMaxVersionNo(CODE)).thenReturn(1);

        AdminReportDto dto = reportAdminService.publish(CODE);

        ArgumentCaptor<SysReportVersionEntity> captor =
                ArgumentCaptor.forClass(SysReportVersionEntity.class);
        verify(reportAdminMapper).insertVersion(captor.capture());
        assertEquals(2, captor.getValue().getVersionNo());
        assertEquals(OLD_SQL, captor.getValue().getSqlTemplate());
        verify(reportAdminMapper).updatePublishState(CODE, "PUBLISHED", 2, "system");
        verify(reportPublishedCache).refresh();
        assertEquals(2, dto.publishedVersionNo());
        assertEquals("PUBLISHED", dto.status());
    }

    @Test
    void deletePublishedReportIsRejected() {
        SysReportDefEntity entity = baseEntity();
        when(reportAdminMapper.findByCode(CODE)).thenReturn(entity);

        BizException ex = assertThrows(BizException.class,
                () -> reportAdminService.deleteReport(CODE));
        assertTrue(ex.getMessage().contains("下线"));
        verify(reportAdminMapper, never()).deleteReport(anyString());
        verify(reportAdminMapper, never()).deleteVersions(anyString());
        verify(reportAdminMapper, never()).updatePublishState(anyString(), anyString(), anyInt(), anyString());
    }

    private SysReportDefEntity baseEntity() {
        SysReportDefEntity entity = new SysReportDefEntity();
        entity.setReportCode(CODE);
        entity.setReportName("持仓估值核对台账");
        entity.setSqlTemplate(OLD_SQL);
        entity.setDateMode("AS_OF_DATE");
        entity.setEnrichmentTypesJson("[\"PORTFOLIO_NAME\",\"ASSET_BASIC\"]");
        entity.setFiltersJson("[]");
        entity.setColumnsJson("[]");
        entity.setMenuConfigJson(MENU_JSON);
        entity.setStatus("PUBLISHED");
        entity.setPublishedVersionNo(1);
        entity.setLastDryRunHash(ReportConfigCodec.sha256(OLD_SQL));
        entity.setRemark("初始备注");
        entity.setUpdatedBy("system");
        return entity;
    }

    private SysReportVersionEntity versionEntity() {
        SysReportVersionEntity snapshot = new SysReportVersionEntity();
        snapshot.setReportCode(CODE);
        snapshot.setVersionNo(1);
        snapshot.setReportName("持仓估值核对台账");
        snapshot.setSqlTemplate(OLD_SQL);
        snapshot.setDateMode("AS_OF_DATE");
        snapshot.setEnrichmentTypesJson("[\"PORTFOLIO_NAME\",\"ASSET_BASIC\"]");
        snapshot.setFiltersJson("[]");
        snapshot.setColumnsJson("[]");
        snapshot.setMenuConfigJson(MENU_JSON);
        snapshot.setRemark("快照备注");
        snapshot.setPublishedBy("system");
        return snapshot;
    }
}
