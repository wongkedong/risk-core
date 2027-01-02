package com.risk.platform.metric;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.SaveAdminMetricRequest;
import com.risk.platform.metric.dto.SaveSystemTemplateRequest;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import com.risk.platform.metric.mapper.mysql.MetricAdminMapper;
import com.risk.platform.metric.mapper.mysql.MetricTemplateMapper;
import com.risk.platform.metric.projector.CkColumnValidator;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.service.MetricAdminService;
import com.risk.platform.metric.service.MetricTemplateService;
import com.risk.platform.metric.service.SystemTemplateAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase 4A Task 2 单元测试：非法 CK 列拦截、跨粒度模块分配拦截、SYSTEM 模板留底护栏与写后缓存刷新。
 */
class MetricAdminServiceTest {

    private MetricAdminMapper adminMapper;
    private MetricTemplateMapper templateMapper;
    private MetricTemplateService metricTemplateService;
    private CkColumnValidator columnValidator;
    private MetricAdminService metricAdminService;
    private SystemTemplateAdminService systemTemplateAdminService;

    @BeforeEach
    void setUp() {
        adminMapper = mock(MetricAdminMapper.class);
        templateMapper = mock(MetricTemplateMapper.class);
        metricTemplateService = mock(MetricTemplateService.class);
        columnValidator = mock(CkColumnValidator.class);
        CkMetricProjector projector = mock(CkMetricProjector.class);
        metricAdminService = new MetricAdminService(adminMapper, metricTemplateService,
                columnValidator, projector);
        systemTemplateAdminService = new SystemTemplateAdminService(adminMapper, templateMapper,
                metricTemplateService);
    }

    private static SaveAdminMetricRequest metricRequest(String code, String table, String column,
                                                        String grain, List<String> moduleKeys) {
        SaveAdminMetricRequest request = new SaveAdminMetricRequest();
        request.setMetricCode(code);
        request.setMetricName("测试指标");
        request.setCategoryCode("TEST");
        request.setCategoryName("测试分类");
        request.setSourceGroup("TEST_GROUP");
        request.setMetricKind("DIRECT_COLUMN");
        request.setSourceTable(table);
        request.setSourceColumn(column);
        request.setValueType("DECIMAL");
        request.setEntityGrain(grain);
        request.setFormatType("AMOUNT");
        request.setModuleKeys(moduleKeys);
        return request;
    }

    private static SaveSystemTemplateRequest templateRequest(String moduleKey, String name,
                                                             List<String> codes, List<String> trends,
                                                             Integer isDefault) {
        SaveSystemTemplateRequest request = new SaveSystemTemplateRequest();
        request.setModuleKey(moduleKey);
        request.setTemplateName(name);
        request.setMetricCodes(codes);
        request.setTrendMetricCodes(trends);
        request.setIsSystemDefault(isDefault);
        return request;
    }

    private static MetricDefDto def(String code, String grain, int trendCapable) {
        return new MetricDefDto(code, code, "CAT", "CAT", "GROUP", "AMOUNT", 2, "",
                trendCapable, "", 0, "DIRECT_COLUMN", "dwd_trn_trade", "COL", "DECIMAL", grain);
    }

    private void stubValidBinding(String table, String column) {
        when(columnValidator.hasColumn(any(), eq(column))).thenReturn(true);
    }

    @Test
    void createMetricRejectsUnknownCkColumn() {
        stubValidBinding("dwd_trn_trade", "KNOWN_COL");
        when(columnValidator.hasColumn(any(), eq("GHOST_COL"))).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("ghost_metric", "dwd_trn_trade", "GHOST_COL", "TRADE", List.of("trade"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).insertMetric(any(MetaMetricEntity.class));
        verify(metricTemplateService, never()).refreshCatalog();
    }

    @Test
    void createMetricRejectsGrainMismatchWithSourceTable() {
        BizException ex = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("wrong_grain", "dwd_trn_trade", "TRAN_SIDE", "HOLDING", List.of("trade"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).insertMetric(any(MetaMetricEntity.class));
    }

    @Test
    void createMetricRejectsCrossGrainModuleAssignment() {
        stubValidBinding("dwd_trn_trade", "TRAN_SIDE");

        BizException ex = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("trade_only", "dwd_trn_trade", "TRAN_SIDE", "TRADE",
                        List.of("trade", "holding"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).insertMetric(any(MetaMetricEntity.class));
    }

    @Test
    void createMetricRejectsUnknownSourceTableAndModule() {
        BizException tableEx = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("bad_table", "unknown_ck_table", "COL", "TRADE", List.of("trade"))));
        assertEquals(ErrorCode.BAD_REQUEST, tableEx.getErrorCode());

        BizException moduleEx = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("bad_module", "dwd_trn_trade", "TRAN_SIDE", "TRADE", List.of("portal"))));
        assertEquals(ErrorCode.BAD_REQUEST, moduleEx.getErrorCode());
    }

    @Test
    void createMetricPersistsAssignmentsAndRefreshesCatalog() {
        stubValidBinding("dwd_trn_trade", "TRAN_SIDE");
        SaveAdminMetricRequest request = metricRequest("new_metric", "dwd_trn_trade", "TRAN_SIDE",
                "TRADE", List.of("trade"));
        when(adminMapper.findByCode("new_metric")).thenReturn(null);

        metricAdminService.createMetric(request);

        verify(adminMapper).insertMetric(any(MetaMetricEntity.class));
        verify(adminMapper).insertModuleAssignment("trade", "new_metric");
        verify(metricTemplateService, times(1)).refreshCatalog();
    }

    @Test
    void createDuplicateMetricCodeThrowsBadRequest() {
        stubValidBinding("dwd_trn_trade", "TRAN_SIDE");
        when(adminMapper.findByCode("dup_metric")).thenReturn(new MetaMetricEntity());

        BizException ex = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("dup_metric", "dwd_trn_trade", "TRAN_SIDE", "TRADE", List.of("trade"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).insertMetric(any(MetaMetricEntity.class));
    }

    @Test
    void createMetricInsertConflictMapsToBadRequest() {
        stubValidBinding("dwd_trn_trade", "TRAN_SIDE");
        when(adminMapper.findByCode("conflict_metric")).thenReturn(null);
        when(adminMapper.insertMetric(any(MetaMetricEntity.class)))
                .thenThrow(new DuplicateKeyException("PRIMARY"));

        BizException ex = assertThrows(BizException.class, () -> metricAdminService.createMetric(
                metricRequest("conflict_metric", "dwd_trn_trade", "TRAN_SIDE", "TRADE", List.of("trade"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).insertModuleAssignment(anyString(), anyString());
    }

    @Test
    void updateMetricReplacesAssignmentsAndRefreshesCatalog() {
        stubValidBinding("dwd_trn_trade", "TRAN_SIDE");
        when(adminMapper.findByCode("old_metric")).thenReturn(new MetaMetricEntity());

        metricAdminService.updateMetric("old_metric",
                metricRequest("old_metric", "dwd_trn_trade", "TRAN_SIDE", "TRADE", List.of("trade")));

        verify(adminMapper).updateMetric(any(MetaMetricEntity.class));
        verify(adminMapper).deleteModuleAssignments("old_metric");
        verify(adminMapper).insertModuleAssignment("trade", "old_metric");
        verify(metricTemplateService).refreshCatalog();
    }

    @Test
    void updateMetricRejectsMetricCodeChange() {
        when(adminMapper.findByCode("old_metric")).thenReturn(new MetaMetricEntity());

        BizException ex = assertThrows(BizException.class, () -> metricAdminService.updateMetric(
                "old_metric", metricRequest("new_metric", "dwd_trn_trade", "TRAN_SIDE", "TRADE",
                        List.of("trade"))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).updateMetric(any(MetaMetricEntity.class));
    }

    @Test
    void deleteMetricRejectsSystemTemplateReference() {
        when(adminMapper.findByCode("used_metric")).thenReturn(new MetaMetricEntity());
        when(adminMapper.countSystemTemplateUsage("used_metric")).thenReturn(2L);

        BizException ex = assertThrows(BizException.class,
                () -> metricAdminService.deleteMetric("used_metric"));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).deleteMetric(anyString());
        verify(metricTemplateService, never()).refreshCatalog();
    }

    @Test
    void deleteMetricRemovesAssignmentsAndRefreshesCatalog() {
        when(adminMapper.findByCode("free_metric")).thenReturn(new MetaMetricEntity());
        when(adminMapper.countSystemTemplateUsage("free_metric")).thenReturn(0L);

        metricAdminService.deleteMetric("free_metric");

        verify(adminMapper).deleteModuleAssignments("free_metric");
        verify(adminMapper).deleteMetric("free_metric");
        verify(metricTemplateService).refreshCatalog();
    }

    @Test
    void createSystemTemplateValidatesCatalogAndGrain() {
        when(metricTemplateService.getCatalog("overview")).thenReturn(List.of(def("nav", "PORTFOLIO", 1)));
        when(adminMapper.countSystemTemplates("overview")).thenReturn(1L);

        BizException unknownEx = assertThrows(BizException.class, () -> systemTemplateAdminService
                .createSystemTemplate(templateRequest("overview", "系统模板", List.of("ghost"), List.of(), 0)));
        assertEquals(ErrorCode.BAD_REQUEST, unknownEx.getErrorCode());

        BizException trendEx = assertThrows(BizException.class, () -> systemTemplateAdminService
                .createSystemTemplate(templateRequest("overview", "系统模板",
                        List.of("nav"), List.of("nav", "lj_nav"), 0)));
        assertEquals(ErrorCode.BAD_REQUEST, trendEx.getErrorCode());
    }

    @Test
    void createFirstSystemTemplateForcesDefaultAndRefreshes() {
        when(metricTemplateService.getCatalog("overview")).thenReturn(List.of(def("nav", "PORTFOLIO", 1)));
        when(adminMapper.countSystemTemplates("overview")).thenReturn(0L);
        when(templateMapper.insertTemplate(any(UserMetricTemplateEntity.class))).thenAnswer(inv -> {
            inv.<UserMetricTemplateEntity>getArgument(0).setId(11L);
            return 1;
        });

        systemTemplateAdminService.createSystemTemplate(
                templateRequest("overview", "默认系统模板", List.of("nav"), List.of("nav"), 0));

        verify(templateMapper).insertTemplate(any(UserMetricTemplateEntity.class));
        verify(adminMapper).setSystemDefaultExclusive("overview", 11L);
        verify(metricTemplateService).refreshCatalog();
    }

    @Test
    void createSystemTemplateWithDefaultClearsOtherDefaults() {
        when(metricTemplateService.getCatalog("trade")).thenReturn(List.of(def("trade_amount", "TRADE", 1)));
        when(adminMapper.countSystemTemplates("trade")).thenReturn(2L);
        when(templateMapper.insertTemplate(any(UserMetricTemplateEntity.class))).thenAnswer(inv -> {
            inv.<UserMetricTemplateEntity>getArgument(0).setId(12L);
            return 1;
        });

        systemTemplateAdminService.createSystemTemplate(
                templateRequest("trade", "新默认模板", List.of("trade_amount"), List.of(), 1));

        verify(adminMapper).setSystemDefaultExclusive("trade", 12L);
        verify(metricTemplateService).refreshCatalog();
    }

    @Test
    void deleteLastSystemTemplateIsBlocked() {
        when(templateMapper.findById(5L)).thenReturn(systemTemplate(5L, "overview", 1));
        when(adminMapper.countSystemTemplates("overview")).thenReturn(1L);

        BizException ex = assertThrows(BizException.class,
                () -> systemTemplateAdminService.deleteSystemTemplate(5L));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(templateMapper, never()).deleteTemplate(anyLong());
        verify(metricTemplateService, never()).refreshCatalog();
    }

    @Test
    void deleteSoleDefaultSystemTemplateIsBlocked() {
        when(templateMapper.findById(6L)).thenReturn(systemTemplate(6L, "overview", 1));
        when(adminMapper.countSystemTemplates("overview")).thenReturn(2L);
        when(adminMapper.countSystemDefaults("overview", 6L)).thenReturn(0L);

        BizException ex = assertThrows(BizException.class,
                () -> systemTemplateAdminService.deleteSystemTemplate(6L));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(templateMapper, never()).deleteTemplate(anyLong());
    }

    @Test
    void updateUnsettingSoleDefaultIsBlocked() {
        when(templateMapper.findById(7L)).thenReturn(systemTemplate(7L, "holding", 1));
        when(metricTemplateService.getCatalog("holding")).thenReturn(List.of(
                def("hold_amount", "HOLDING", 1)));
        when(adminMapper.countSystemDefaults("holding", 7L)).thenReturn(0L);

        BizException ex = assertThrows(BizException.class, () -> systemTemplateAdminService
                .updateSystemTemplate(7L, templateRequest("holding", "唯一默认", List.of("hold_amount"),
                        List.of(), 0)));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(adminMapper, never()).updateSystemTemplate(any(UserMetricTemplateEntity.class));
    }

    @Test
    void updateSystemTemplateSucceedsAndRefreshes() {
        when(templateMapper.findById(8L)).thenReturn(systemTemplate(8L, "holding", 0));
        when(metricTemplateService.getCatalog("holding")).thenReturn(List.of(
                def("hold_amount", "HOLDING", 1)));
        when(adminMapper.countSystemDefaults("holding", 8L)).thenReturn(1L);

        systemTemplateAdminService.updateSystemTemplate(8L,
                templateRequest("holding", "更新后的模板", List.of("hold_amount"), List.of("hold_amount"), 0));

        verify(adminMapper).updateSystemTemplate(any(UserMetricTemplateEntity.class));
        verify(adminMapper, never()).setSystemDefaultExclusive(anyString(), any());
        verify(metricTemplateService).refreshCatalog();
    }

    @Test
    void systemTemplateRejectsPrivateScope() {
        UserMetricTemplateEntity priv = systemTemplate(9L, "overview", 0);
        priv.setScope("PRIVATE");
        when(templateMapper.findById(9L)).thenReturn(priv);

        BizException ex = assertThrows(BizException.class,
                () -> systemTemplateAdminService.deleteSystemTemplate(9L));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    private static UserMetricTemplateEntity systemTemplate(Long id, String moduleKey, int isDefault) {
        UserMetricTemplateEntity entity = new UserMetricTemplateEntity();
        entity.setId(id);
        entity.setModuleKey(moduleKey);
        entity.setTemplateName("系统模板");
        entity.setScope("SYSTEM");
        entity.setIsSystemDefault(isDefault);
        entity.setMetricCodesJson("[\"nav\"]");
        entity.setTrendMetricCodesJson("[]");
        return entity;
    }
}
