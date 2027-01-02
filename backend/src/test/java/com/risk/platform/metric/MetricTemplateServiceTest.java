package com.risk.platform.metric;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.metric.controller.MetricPlatformController;
import com.risk.platform.metric.dto.CopyMetricTemplateRequest;
import com.risk.platform.metric.dto.MetricTemplateDto;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.dto.SaveMetricTemplateRequest;
import com.risk.platform.metric.entity.MetaMetricEntity;
import com.risk.platform.metric.entity.UserMetricTemplateEntity;
import com.risk.platform.metric.mapper.mysql.MetricMetadataMapper;
import com.risk.platform.metric.mapper.mysql.MetricTemplateMapper;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 2C Task 1 单元测试：白名单校验、权限隔离、趋势上限与默认模板解析（全离线）。
 */
class MetricTemplateServiceTest {

    private static final String MODULE = "overview";
    private static final UserPrincipal USER = new UserPrincipal(10L, "tester", "测试用户", "USER", "ALL");
    private static final String BASE_CODES =
            "[\"port_id\",\"port_name\",\"port_type\",\"ccy\",\"managers\",\"deal_dept\",\"vdate\",\"mdate\",\"port_stat\"]";
    private static final String VAL_CODES =
            "[\"nav\",\"lj_nav\",\"net_asset\",\"total_asset\",\"total_liability\",\"shares\",\"lever_ratio\"]";
    private static final String ALL_CODES = BASE_CODES.substring(0, BASE_CODES.length() - 1)
            + "," + VAL_CODES.substring(1);

    private MetricMetadataMapper metadataMapper;
    private MetricTemplateMapper templateMapper;
    private MetricTemplateService service;
    private final List<UserMetricTemplateEntity> templates = new ArrayList<>();
    private final Map<String, Long> defaults = new HashMap<>();
    private long nextId = 100L;

    @BeforeEach
    void setUp() {
        RequestContext.set(USER);
        metadataMapper = mock(MetricMetadataMapper.class);
        templateMapper = mock(MetricTemplateMapper.class);
        service = new MetricTemplateService(metadataMapper, templateMapper, null);

        when(metadataMapper.findEnabledByModule(MODULE)).thenAnswer(inv -> catalog());
        templates.add(template(1L, "全部基础指标", "SYSTEM", null, 1, ALL_CODES, "[\"nav\",\"lj_nav\"]"));
        templates.add(template(2L, "产品基本信息", "SYSTEM", null, 0, BASE_CODES, "[]"));
        templates.add(template(3L, "估值规模概览", "SYSTEM", null, 0, VAL_CODES,
                "[\"nav\",\"lj_nav\",\"net_asset\"]"));
        templates.add(template(4L, "他人模板", "PRIVATE", 99L, 0, "[\"nav\"]", "[]"));

        when(templateMapper.findVisibleTemplates(anyString(), anyLong())).thenAnswer(inv -> {
            String moduleKey = inv.getArgument(0);
            Long userId = inv.getArgument(1);
            return templates.stream().filter(t -> moduleKey.equals(t.getModuleKey())
                    && ("SYSTEM".equals(t.getScope())
                    || ("PRIVATE".equals(t.getScope()) && Objects.equals(t.getOwnerUserId(), userId)))).toList();
        });
        when(templateMapper.findById(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            return templates.stream().filter(t -> Objects.equals(t.getId(), id)).findFirst().orElse(null);
        });
        when(templateMapper.findDefaultTemplateId(anyLong(), anyString()))
                .thenAnswer(inv -> defaults.get(inv.getArgument(1)));
        when(templateMapper.insertTemplate(any())).thenAnswer(inv -> {
            UserMetricTemplateEntity e = inv.getArgument(0);
            e.setId(nextId++);
            templates.add(e);
            return 1;
        });
        when(templateMapper.updateTemplate(any())).thenReturn(1);
        when(templateMapper.deleteTemplate(anyLong())).thenAnswer(inv ->
                templates.removeIf(t -> Objects.equals(t.getId(), inv.getArgument(0))) ? 1 : 0);
        when(templateMapper.upsertDefault(anyLong(), anyString(), anyLong())).thenAnswer(inv -> {
            defaults.put(inv.getArgument(1), inv.getArgument(2));
            return 1;
        });
        when(templateMapper.deleteDefaultByTemplateId(anyLong())).thenAnswer(inv ->
                defaults.values().removeIf(id -> Objects.equals(id, inv.getArgument(0))) ? 1 : 0);
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void catalogReturnsEnabledDefinitionsWithTrendAndSourceGroup() {
        assertEquals(16, service.getCatalog(MODULE).size());
        assertEquals("VAL_SUMMARY", service.getCatalog(MODULE).get(9).sourceGroup());
        assertEquals("NAV", service.getCatalog(MODULE).get(9).formatType());
        assertEquals(4, service.getCatalog(MODULE).get(9).decimalPlaces());
        assertEquals(1, service.getCatalog(MODULE).get(9).trendCapable());
        assertEquals(0, service.getCatalog(MODULE).get(0).trendCapable());
    }

    @Test
    void listTemplatesPutsSystemFirstAndExcludesOthersPrivate() {
        defaults.put(MODULE, 2L);
        List<MetricTemplateDto> result = service.listTemplates(MODULE);
        assertEquals(3, result.size());
        assertEquals("SYSTEM", result.get(0).scope());
        assertEquals("SYSTEM", result.get(1).scope());
        assertEquals("SYSTEM", result.get(2).scope());
        assertFalse(result.get(0).isDefault());
        assertTrue(result.get(1).isDefault());
        assertFalse(result.get(2).isDefault());
    }

    @Test
    void createTemplateRejectsUnauthorizedMetricAndNonTrendMetric() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BizException.class,
                () -> service.createTemplate(request(List.of("nav", "secret_metric"), List.of("nav"))))
                .getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BizException.class,
                () -> service.createTemplate(request(List.of("port_id", "nav"), List.of("port_id"))))
                .getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BizException.class,
                () -> service.createTemplate(request(List.of("port_id", "nav"), List.of("lj_nav"))))
                .getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BizException.class,
                () -> service.createTemplate(request(List.of(), List.of())))
                .getErrorCode());
    }

    @Test
    void createTemplateRejectsSevenTrendMetrics() {
        SaveMetricTemplateRequest req = request(VAL_CODES_LIST,
                List.of("nav", "lj_nav", "net_asset", "total_asset", "total_liability", "shares", "lever_ratio"));
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BizException.class, () -> service.createTemplate(req)).getErrorCode());
    }

    @Test
    void updateOrDeleteSystemAndOthersPrivateTemplateForbidden() {
        SaveMetricTemplateRequest req = request(List.of("nav"), List.of("nav"));
        CopyMetricTemplateRequest copyReq = copyRequest("副本");
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.updateTemplate(1L, req)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.deleteTemplate(1L)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.updateTemplate(4L, req)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.deleteTemplate(4L)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.copyTemplate(4L, copyReq)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.setDefaultTemplate(4L)).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.resolveTemplate(MODULE, 4L)).getErrorCode());
    }

    @Test
    void copySystemTemplateAndSetAsPersonalDefault() {
        MetricTemplateDto copy = service.copyTemplate(1L, copyRequest("我的全部基础指标"));
        assertEquals("PRIVATE", copy.scope());
        assertEquals(USER.id(), copy.ownerUserId());
        assertEquals(16, copy.metricCodes().size());
        assertEquals(List.of("nav", "lj_nav"), copy.trendMetricCodes());
        assertFalse(copy.isDefault());

        service.setDefaultTemplate(copy.id());
        ResolvedTemplate resolved = service.resolveTemplate(MODULE, null);
        assertEquals(copy.id(), resolved.templateId());
        assertEquals(16, resolved.metricDefs().size());
        assertEquals(2, resolved.trendMetricDefs().size());
        assertEquals(List.of("BASE_INFO", "VAL_SUMMARY"), resolved.sourceGroups());
    }

    @Test
    void createTemplateDeduplicatesPreservingOrderAndDeleteClearsDefault() {
        MetricTemplateDto created = service.createTemplate(
                request(List.of("nav", "nav", "port_name"), List.of("nav", "nav")));
        assertEquals(List.of("nav", "port_name"), created.metricCodes());
        assertEquals(List.of("nav"), created.trendMetricCodes());

        service.setDefaultTemplate(created.id());
        assertEquals(created.id(), service.resolveTemplate(MODULE, null).templateId());
        service.deleteTemplate(created.id());
        assertFalse(defaults.containsKey(MODULE));
        assertEquals(1L, service.resolveTemplate(MODULE, null).templateId());
        assertEquals(List.of("nav", "lj_nav"),
                service.resolveTemplate(MODULE, null).trendMetricDefs().stream()
                        .map(d -> d.metricCode()).toList());
    }

    @Test
    void holdingTemplateRejectsPortfolioGrainAndAcceptsHoldingGrain() {
        when(metadataMapper.findEnabledByModule("holding")).thenReturn(List.of(
                grainMetric("nav", "dwd_val_summary", "NAV", "DECIMAL", "PORTFOLIO"),
                grainMetric("full_mv", "vw_tag_val_pt_detail", "FULL_MV", "DECIMAL", "HOLDING")));

        SaveMetricTemplateRequest bad = holdingRequest(List.of("nav"));
        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(bad));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());

        MetricTemplateDto created = service.createTemplate(holdingRequest(List.of("full_mv")));
        assertEquals("holding", created.moduleKey());
        assertEquals(List.of("full_mv"), created.metricCodes());
    }

    @Test
    void tradeTemplateRejectsPortfolioGrainAndAcceptsTradeAndAssetGrain() {
        when(metadataMapper.findEnabledByModule("trade")).thenReturn(List.of(
                grainMetric("nav", "dwd_val_summary", "NAV", "DECIMAL", "PORTFOLIO"),
                grainMetric("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE"),
                grainMetric("sec_type", "dwd_ast_info", "SEC_TYPE", "TEXT", "ASSET")));

        SaveMetricTemplateRequest bad = tradeRequest(List.of("nav", "long_amount"));
        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(bad));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());

        MetricTemplateDto created = service.createTemplate(tradeRequest(List.of("long_amount", "sec_type")));
        assertEquals("trade", created.moduleKey());
        assertEquals(List.of("long_amount", "sec_type"), created.metricCodes());
    }

    @Test
    void refreshCatalogFlagsGrainMismatchWithSourceTable() {
        MetaMetricEntity valid = grainMetric("nav", "dwd_val_summary", "NAV", "DECIMAL", "PORTFOLIO");
        MetaMetricEntity mismatch = grainMetric("full_mv", "dwd_val_summary", "FULL_MV",
                "DECIMAL", "HOLDING");
        when(metadataMapper.findAllEnabled()).thenReturn(List.of(valid, mismatch));

        var result = service.refreshCatalog();

        assertEquals(2, result.totalMetrics());
        assertEquals(1, result.validCount());
        assertEquals(List.of("full_mv"), result.invalidMetricCodes());
    }

    @Test
    void refreshEndpointRequiresAdminRole() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new MetricPlatformController(service, new AdminAccessPolicy()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(post("/api/platform/metrics/refresh"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void controllerMapsValidationAndPermissionErrorsToHttpCodes() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new MetricPlatformController(service, new AdminAccessPolicy()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        mockMvc.perform(get("/api/platform/metrics/templates").param("moduleKey", MODULE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].scope").value("SYSTEM"))
                .andExpect(jsonPath("$.data[0].isDefault").value(false));
        mockMvc.perform(post("/api/platform/metrics/templates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleKey\":\"overview\",\"templateName\":\"bad\","
                                + "\"metricCodes\":[\"not_allowed\"],\"trendMetricCodes\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(put("/api/platform/metrics/templates/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleKey\":\"overview\",\"templateName\":\"bad\","
                                + "\"metricCodes\":[\"nav\"],\"trendMetricCodes\":[]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private static final List<String> VAL_CODES_LIST = List.of(
            "nav", "lj_nav", "net_asset", "total_asset", "total_liability", "shares", "lever_ratio");

    private static SaveMetricTemplateRequest request(List<String> metricCodes, List<String> trendCodes) {
        SaveMetricTemplateRequest req = new SaveMetricTemplateRequest();
        req.setModuleKey(MODULE);
        req.setTemplateName("自定义模板");
        req.setMetricCodes(metricCodes);
        req.setTrendMetricCodes(trendCodes);
        return req;
    }

    private static SaveMetricTemplateRequest holdingRequest(List<String> metricCodes) {
        SaveMetricTemplateRequest req = new SaveMetricTemplateRequest();
        req.setModuleKey("holding");
        req.setTemplateName("持仓自定义模板");
        req.setMetricCodes(metricCodes);
        req.setTrendMetricCodes(List.of());
        return req;
    }

    private static SaveMetricTemplateRequest tradeRequest(List<String> metricCodes) {
        SaveMetricTemplateRequest req = new SaveMetricTemplateRequest();
        req.setModuleKey("trade");
        req.setTemplateName("交易自定义模板");
        req.setMetricCodes(metricCodes);
        req.setTrendMetricCodes(List.of());
        return req;
    }

    private static MetaMetricEntity grainMetric(String code, String table, String column,
                                                String valueType, String entityGrain) {
        MetaMetricEntity e = new MetaMetricEntity();
        e.setMetricCode(code);
        e.setMetricName(code);
        e.setCategoryCode("CAT");
        e.setCategoryName("CAT");
        e.setSourceGroup("GROUP");
        e.setMetricKind("DIRECT_COLUMN");
        e.setSourceTable(table);
        e.setSourceColumn(column);
        e.setValueType(valueType);
        e.setEntityGrain(entityGrain);
        e.setFormatType("AMOUNT");
        e.setDecimalPlaces(2);
        e.setUnit("");
        e.setTrendCapable(0);
        e.setStatus(1);
        e.setEnabled(1);
        e.setSortOrder(1);
        return e;
    }

    private static CopyMetricTemplateRequest copyRequest(String templateName) {
        CopyMetricTemplateRequest req = new CopyMetricTemplateRequest();
        req.setTemplateName(templateName);
        return req;
    }

    private static UserMetricTemplateEntity template(long id, String name, String scope, Long ownerId,
                                                     int systemDefault, String codes, String trends) {
        UserMetricTemplateEntity e = new UserMetricTemplateEntity();
        e.setId(id);
        e.setModuleKey(MODULE);
        e.setTemplateName(name);
        e.setScope(scope);
        e.setOwnerUserId(ownerId);
        e.setIsSystemDefault(systemDefault);
        e.setMetricCodesJson(codes);
        e.setTrendMetricCodesJson(trends);
        return e;
    }

    private static List<MetaMetricEntity> catalog() {
        String[] codes = {"port_id", "port_name", "port_type", "ccy", "managers", "deal_dept", "vdate", "mdate",
                "port_stat", "nav", "lj_nav", "net_asset", "total_asset", "total_liability", "shares", "lever_ratio"};
        List<MetaMetricEntity> rows = new ArrayList<>();
        for (int i = 0; i < codes.length; i++) {
            boolean val = i >= 9;
            rows.add(metric(codes[i], val ? "VAL_SUMMARY" : "BASE_INFO",
                    val ? (i < 11 ? "NAV" : (i == 14 ? "NUMBER" : (i == 15 ? "RATIO" : "AMOUNT"))) : "TEXT",
                    i < 11 && i >= 9 ? 4 : 2, val ? 1 : 0, i + 1));
        }
        return rows;
    }

    private static MetaMetricEntity metric(String code, String group, String format,
                                           int decimals, int trendCapable, int sortOrder) {
        MetaMetricEntity e = new MetaMetricEntity();
        e.setMetricCode(code);
        e.setSourceGroup(group);
        e.setFormatType(format);
        e.setDecimalPlaces(decimals);
        e.setUnit("");
        e.setTrendCapable(trendCapable);
        e.setStatus(1);
        e.setEnabled(1);
        e.setSortOrder(sortOrder);
        return e;
    }
}
