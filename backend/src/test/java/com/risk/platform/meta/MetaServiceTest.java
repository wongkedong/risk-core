package com.risk.platform.meta;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.auth.service.JwtTokenService;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.config.JwtAuthFilter;
import com.risk.platform.config.JwtProperties;
import com.risk.platform.meta.controller.MetaController;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.dto.SystemContextDto;
import com.risk.platform.meta.mapper.ck.PortfolioMetaCkMapper;
import com.risk.platform.meta.mapper.mysql.SysConfigMapper;
import com.risk.platform.meta.service.MetaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Task 3 单元测试：平台日读写、字典缓存、组合主数据缓存与权限过滤（全离线）。
 */
class MetaServiceTest {

    private SysConfigMapper sysConfigMapper;
    private PortfolioMetaCkMapper portfolioMetaCkMapper;
    private PortfolioAccessPolicy portfolioAccessPolicy;
    private MetaService metaService;
    private final AdminAccessPolicy adminAccessPolicy = new AdminAccessPolicy();

    @BeforeEach
    void setUp() {
        sysConfigMapper = mock(SysConfigMapper.class);
        portfolioMetaCkMapper = mock(PortfolioMetaCkMapper.class);
        portfolioAccessPolicy = mock(PortfolioAccessPolicy.class);
        metaService = new MetaService(sysConfigMapper,
                portfolioMetaCkMapper, portfolioAccessPolicy);
        when(sysConfigMapper.findConfigValue("platform_date")).thenReturn("2026-12-31");
        when(sysConfigMapper.findConfigValue("default_date_range_days")).thenReturn("90");
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void systemContextReturnsSeededValues() {
        SystemContextDto context = metaService.getSystemContext();
        assertEquals(LocalDate.of(2026, 12, 31), context.getPlatformDate());
        assertEquals(90, context.getDefaultDateRangeDays());
    }

    @Test
    void systemContextMissingConfigThrowsNotFound() {
        when(sysConfigMapper.findConfigValue("platform_date")).thenReturn(null);
        BizException ex = assertThrows(BizException.class, () -> metaService.getSystemContext());
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void updatePlatformDatePersistsAndInvalidatesPortfolioCache() {
        when(portfolioMetaCkMapper.findValidPortfolios(any(LocalDate.class)))
                .thenReturn(List.of(portfolio("P1", "稳健一号", "稳健"), portfolio("P2", "成长二号", "成长")));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenAnswer(inv -> new LinkedHashSet<>(
                inv.<Collection<String>>getArgument(0)));
        when(sysConfigMapper.updateConfigValue("platform_date", "2027-01-01")).thenReturn(1);

        assertEquals(2, metaService.listPortfolios(null).size());
        assertEquals(2, metaService.listPortfolios(null).size());
        verify(portfolioMetaCkMapper, times(1)).findValidPortfolios(any(LocalDate.class));

        SystemContextDto updated = metaService.updatePlatformDate(LocalDate.of(2027, 1, 1));
        assertEquals(LocalDate.of(2027, 1, 1), updated.getPlatformDate());
        assertEquals(90, updated.getDefaultDateRangeDays());
        verify(sysConfigMapper).updateConfigValue("platform_date", "2027-01-01");

        assertEquals(2, metaService.listPortfolios(null).size());
        verify(portfolioMetaCkMapper, times(2)).findValidPortfolios(any(LocalDate.class));
    }

    @Test
    void updatePlatformDateMissingConfigThrowsNotFound() {
        when(sysConfigMapper.updateConfigValue("platform_date", "2027-01-01")).thenReturn(0);
        BizException ex = assertThrows(BizException.class,
                () -> metaService.updatePlatformDate(LocalDate.of(2027, 1, 1)));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void updatePlatformDateNullThrowsBadRequest() {
        BizException ex = assertThrows(BizException.class, () -> metaService.updatePlatformDate(null));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verify(sysConfigMapper, never()).updateConfigValue("platform_date", null);
    }

    @Test
    void updatePlatformDateWithoutLoginThrowsUnauthorized() {
        RequestContext.clear();
        BizException ex = assertThrows(BizException.class,
                () -> metaService.updatePlatformDate(LocalDate.of(2027, 1, 1)));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        verify(sysConfigMapper, never()).updateConfigValue("platform_date", "2027-01-01");
    }

    @Test
    void updatePlatformDateWithNonAdminRoleThrowsForbidden() {
        RequestContext.set(new UserPrincipal(2L, "analyst", "分析用户", "USER", "ALL"));
        BizException ex = assertThrows(BizException.class,
                () -> metaService.updatePlatformDate(LocalDate.of(2027, 1, 1)));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        verify(sysConfigMapper, never()).updateConfigValue("platform_date", "2027-01-01");
    }

    @Test
    void putPlatformDateWithLoginPersistsAndInvalidatesCache() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("unit-test-jwt-secret-key-0123456789abcdef");
        properties.setExpirationMinutes(120);
        JwtTokenService jwtTokenService = new JwtTokenService(properties);
        String token = jwtTokenService.generateToken(
                new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(portfolioMetaCkMapper.findValidPortfolios(any(LocalDate.class)))
                .thenReturn(List.of(portfolio("P1", "稳健一号", "稳健")));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenReturn(Set.of("P1"));
        when(sysConfigMapper.updateConfigValue("platform_date", "2027-01-01")).thenReturn(1);

        metaService.listPortfolios(null);
        verify(portfolioMetaCkMapper, times(1)).findValidPortfolios(any(LocalDate.class));

        ObjectMapper objectMapper = new ObjectMapper()
                .findAndRegisterModules()
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MetaController(metaService, adminAccessPolicy))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json
                        .MappingJackson2HttpMessageConverter(objectMapper))
                .addFilters(new JwtAuthFilter(jwtTokenService, objectMapper))
                .build();
        mockMvc.perform(put("/api/meta/platform-date")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platformDate\":\"2027-01-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.platformDate").value("2027-01-01"))
                .andExpect(jsonPath("$.data.defaultDateRangeDays").value(90));

        verify(sysConfigMapper).updateConfigValue("platform_date", "2027-01-01");
        metaService.listPortfolios(null);
        verify(portfolioMetaCkMapper, times(2)).findValidPortfolios(any(LocalDate.class));
        org.junit.jupiter.api.Assertions.assertNull(RequestContext.get());
    }

    @Test
    void putPlatformDateWithUserRoleReturns403() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("unit-test-jwt-secret-key-0123456789abcdef");
        properties.setExpirationMinutes(120);
        JwtTokenService jwtTokenService = new JwtTokenService(properties);
        String token = jwtTokenService.generateToken(
                new UserPrincipal(2L, "analyst", "分析用户", "USER", "CUSTOM"));
        ObjectMapper objectMapper = new ObjectMapper()
                .findAndRegisterModules()
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MetaController(metaService, adminAccessPolicy))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json
                        .MappingJackson2HttpMessageConverter(objectMapper))
                .addFilters(new JwtAuthFilter(jwtTokenService, objectMapper))
                .build();

        mockMvc.perform(put("/api/meta/platform-date")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platformDate\":\"2027-01-01\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("权限不足，仅管理员可操作"));
        verify(sysConfigMapper, never()).updateConfigValue("platform_date", "2027-01-01");
    }

    @Test
    void listPortfoliosUsesCurrentPlatformDateAndDeduplicatesKeepingLast() {
        when(portfolioMetaCkMapper.findValidPortfolios(LocalDate.of(2026, 12, 31))).thenReturn(List.of(
                portfolio("P1", "旧名称", "旧简称"),
                portfolio("P2", "成长二号", "成长"),
                portfolio("P1", "新名称", "新简称")));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenAnswer(inv -> new LinkedHashSet<>(
                inv.<Collection<String>>getArgument(0)));

        List<PortfolioItemDto> result = metaService.listPortfolios(null);

        assertEquals(2, result.size());
        assertEquals("P1", result.get(0).getPortId());
        assertEquals("新名称", result.get(0).getPortName());
        assertEquals("P2", result.get(1).getPortId());
        verify(portfolioMetaCkMapper, times(1)).findValidPortfolios(LocalDate.of(2026, 12, 31));
    }

    @Test
    void listPortfoliosFiltersByAccessPolicyAndKeyword() {
        when(portfolioMetaCkMapper.findValidPortfolios(any(LocalDate.class)))
                .thenReturn(List.of(portfolio("P1", "稳健一号", "稳健"), portfolio("P2", "成长二号", "成长")));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenReturn(Set.of("P1", "P2"));

        List<PortfolioItemDto> all = metaService.listPortfolios(null);
        assertEquals(2, all.size());

        List<PortfolioItemDto> byName = metaService.listPortfolios("稳健");
        assertEquals(1, byName.size());
        assertEquals("P1", byName.get(0).getPortId());

        List<PortfolioItemDto> byCode = metaService.listPortfolios("p2");
        assertEquals(1, byCode.size());
        assertEquals("P2", byCode.get(0).getPortId());

        verify(portfolioMetaCkMapper, times(1)).findValidPortfolios(any(LocalDate.class));
    }

    @Test
    void listPortfoliosNormalizesJsonManagersToDisplayLabel() {
        PortfolioItemDto jsonManagers = portfolio("P1", "稳健一号", "稳健");
        jsonManagers.setManagers("{\"label\":\"投资经理5 \",\"key\":\"panqing\"}");
        PortfolioItemDto plainManagers = portfolio("P2", "成长二号", "成长");
        plainManagers.setManagers("pengxinyue");
        when(portfolioMetaCkMapper.findValidPortfolios(any(LocalDate.class)))
                .thenReturn(List.of(jsonManagers, plainManagers));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenReturn(Set.of("P1", "P2"));

        List<PortfolioItemDto> result = metaService.listPortfolios(null);

        assertEquals("投资经理5", result.get(0).getManagers());
        assertEquals("pengxinyue", result.get(1).getManagers());
    }

    @Test
    void listPortfoliosCustomScopeOnlyReturnsAuthorized() {
        when(portfolioMetaCkMapper.findValidPortfolios(any(LocalDate.class)))
                .thenReturn(List.of(portfolio("P1", "稳健一号", "稳健"), portfolio("P2", "成长二号", "成长")));
        when(portfolioAccessPolicy.filterReadable(anyCollection())).thenReturn(Set.of("P2"));

        List<PortfolioItemDto> result = metaService.listPortfolios(null);
        assertEquals(1, result.size());
        assertEquals("P2", result.get(0).getPortId());
    }

    @Test
    void updatePlatformDateWithInvalidDateFormatReturns400() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MetaController(metaService, adminAccessPolicy))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(put("/api/meta/platform-date")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platformDate\":\"2027/01/01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        verify(sysConfigMapper, never()).updateConfigValue("platform_date", "2027/01/01");
    }

    private static PortfolioItemDto portfolio(String portId, String name, String portRe) {
        PortfolioItemDto item = new PortfolioItemDto();
        item.setPortId(portId);
        item.setPortName(name);
        item.setPortRe(portRe);
        item.setPortType("单组合");
        item.setCcy("CNY");
        item.setVdate(LocalDate.of(2026, 1, 1));
        item.setMdate(LocalDate.of(2099, 12, 31));
        return item;
    }
}
