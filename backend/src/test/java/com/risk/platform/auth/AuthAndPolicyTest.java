package com.risk.platform.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.Result;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.controller.AuthController;
import com.risk.platform.auth.entity.SysUser;
import com.risk.platform.auth.mapper.mysql.SysUserMapper;
import com.risk.platform.auth.service.AuthService;
import com.risk.platform.auth.service.DbPortfolioAccessPolicy;
import com.risk.platform.auth.service.JwtTokenService;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.config.JwtAuthFilter;
import com.risk.platform.config.JwtProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.sql.SQLTimeoutException;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Task 2 单元测试：登录、JWT、JwtAuthFilter 与组合权限守卫（全部离线执行）。
 */
class AuthAndPolicyTest {

    private static final String RAW_PASSWORD = "Risk@123456";
    private static final String BCRYPT_HASH =
            "$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW";

    private SysUserMapper sysUserMapper;
    private JwtTokenService jwtTokenService;
    private DbPortfolioAccessPolicy accessPolicy;
    private JwtAuthFilter jwtAuthFilter;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("unit-test-jwt-secret-key-0123456789abcdef");
        properties.setExpirationMinutes(120);
        jwtTokenService = new JwtTokenService(properties);
        sysUserMapper = mock(SysUserMapper.class);
        AuthService authService = new AuthService(sysUserMapper, jwtTokenService);
        accessPolicy = new DbPortfolioAccessPolicy(sysUserMapper);

        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        jwtAuthFilter = new JwtAuthFilter(jwtTokenService, objectMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(jwtAuthFilter)
                .build();
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void loginSuccessReturnsJwtAndUserInfo() throws Exception {
        when(sysUserMapper.findByUsername("tester")).thenReturn(enabledUser(1L, "tester", "ALL"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tester\",\"password\":\"" + RAW_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(7200))
                .andExpect(jsonPath("$.data.user.username").value("tester"))
                .andExpect(jsonPath("$.data.user.dataScope").value("ALL"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void loginWrongPasswordOrUnknownAccountReturns401() throws Exception {
        when(sysUserMapper.findByUsername("tester")).thenReturn(enabledUser(1L, "tester", "ALL"));
        when(sysUserMapper.findByUsername("ghost")).thenReturn(null);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tester\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").doesNotExist());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ghost\",\"password\":\"" + RAW_PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void loginDisabledAccountReturns403() throws Exception {
        SysUser disabled = enabledUser(2L, "tester", "ALL");
        disabled.setStatus(0);
        when(sysUserMapper.findByUsername("tester")).thenReturn(disabled);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tester\",\"password\":\"" + RAW_PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("账号已停用"));
    }

    @Test
    void loginBlankCredentialsReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void meWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertNull(RequestContext.get());
    }

    @Test
    void meWithValidTokenReturnsCurrentUser() throws Exception {
        UserPrincipal principal = new UserPrincipal(1L, "tester", "测试用户", "USER", "ALL");
        String token = jwtTokenService.generateToken(principal);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.username").value("tester"))
                .andExpect(jsonPath("$.data.realName").value("测试用户"))
                .andExpect(jsonPath("$.data.roleCode").value("USER"))
                .andExpect(jsonPath("$.data.dataScope").value("ALL"));
        assertNull(RequestContext.get());
    }

    @Test
    void meWithInvalidTokenReturns401AndClearsContext() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertNull(RequestContext.get());
    }

    @Test
    void filterWhitelistAllowsHealthAndLoginButBlocksProtectedPath() throws Exception {
        MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/api/health");
        MockFilterChain healthChain = new MockFilterChain();
        jwtAuthFilter.doFilter(healthRequest, new MockHttpServletResponse(), healthChain);
        assertNotNull(healthChain.getRequest(), "GET /api/health 应免鉴权放行");

        MockHttpServletRequest loginRequest = new MockHttpServletRequest("POST", "/api/auth/login");
        MockFilterChain loginChain = new MockFilterChain();
        jwtAuthFilter.doFilter(loginRequest, new MockHttpServletResponse(), loginChain);
        assertNotNull(loginChain.getRequest(), "POST /api/auth/login 应免鉴权放行");

        MockHttpServletRequest protectedRequest = new MockHttpServletRequest("GET", "/api/auth/me");
        MockHttpServletResponse protectedResponse = new MockHttpServletResponse();
        MockFilterChain protectedChain = new MockFilterChain();
        jwtAuthFilter.doFilter(protectedRequest, protectedResponse, protectedChain);
        assertNull(protectedChain.getRequest());
        assertEquals(401, protectedResponse.getStatus());
        assertTrue(protectedResponse.getContentAsString().contains("\"code\":\"UNAUTHORIZED\""));
    }

    @Test
    void policyAllScopeAllowsEverythingWithoutQueryingDb() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "USER", "ALL"));

        assertDoesNotThrow(() -> accessPolicy.assertReadable("P-ANY"));
        Set<String> readable = accessPolicy.filterReadable(List.of("P1", "P2"));
        assertEquals(Set.of("P1", "P2"), readable);
        verify(sysUserMapper, never()).findPortIdsByUserId(1L);
    }

    @Test
    void policyCustomScopeAllowsOnlyAuthorizedPortsAndCachesResult() {
        RequestContext.set(new UserPrincipal(2L, "custom_user", "受限用户", "USER", "CUSTOM"));
        when(sysUserMapper.findPortIdsByUserId(2L)).thenReturn(List.of("P1", "P2"));

        assertDoesNotThrow(() -> accessPolicy.assertReadable("P1"));
        BizException forbidden = assertThrows(BizException.class, () -> accessPolicy.assertReadable("P9"));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());
        assertEquals("无权访问该组合: P9", forbidden.getMessage());

        Set<String> readable = accessPolicy.filterReadable(List.of("P1", "P2", "P9"));
        assertEquals(Set.of("P1", "P2"), readable);
        assertFalse(readable.contains("P9"));
        verify(sysUserMapper, times(1)).findPortIdsByUserId(2L);
    }

    @Test
    void policyCustomScopeWithoutAuthorizationDeniesAccess() {
        RequestContext.set(new UserPrincipal(3L, "empty_user", "空授权用户", "USER", "CUSTOM"));
        when(sysUserMapper.findPortIdsByUserId(3L)).thenReturn(List.of());

        assertThrows(BizException.class, () -> accessPolicy.assertReadable("P1"));
        assertTrue(accessPolicy.filterReadable(List.of("P1", "P2")).isEmpty());
    }

    @Test
    void policyWithoutLoginThrowsUnauthorized() {
        RequestContext.clear();
        BizException ex = assertThrows(BizException.class, () -> accessPolicy.assertReadable("P1"));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        assertThrows(BizException.class, () -> accessPolicy.filterReadable(List.of("P1")));
    }

    @Test
    void policyBatchRejectsEmptyBlankAndOverLimitPortIds() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "USER", "ALL"));

        BizException empty = assertThrows(BizException.class, () -> accessPolicy.assertCanAccessAll(List.of()));
        assertEquals(ErrorCode.BAD_REQUEST, empty.getErrorCode());
        assertEquals("请至少选择一个有效组合", empty.getMessage());

        BizException nullList = assertThrows(BizException.class, () -> accessPolicy.assertCanAccessAll(null));
        assertEquals(ErrorCode.BAD_REQUEST, nullList.getErrorCode());

        BizException blank = assertThrows(BizException.class,
                () -> accessPolicy.assertCanAccessAll(List.of("P1", " ")));
        assertEquals(ErrorCode.BAD_REQUEST, blank.getErrorCode());
        assertEquals("请至少选择一个有效组合", blank.getMessage());

        List<String> tooMany = java.util.stream.IntStream.rangeClosed(1, 21)
                .mapToObj(i -> "P" + i).toList();
        BizException overLimit = assertThrows(BizException.class,
                () -> accessPolicy.assertCanAccessAll(tooMany));
        assertEquals(ErrorCode.BAD_REQUEST, overLimit.getErrorCode());
        assertEquals("单次最多支持查询 20 个组合", overLimit.getMessage());
    }

    @Test
    void policyBatchAllScopeAllowsFivePortsWithoutQueryingDb() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "USER", "ALL"));

        assertDoesNotThrow(() -> accessPolicy.assertCanAccessAll(
                List.of("P1", "P2", "P3", "P4", "P5")));
        verify(sysUserMapper, never()).findPortIdsByUserId(1L);
    }

    @Test
    void policyBatchCustomScopeForbidsWhenAnyPortUnauthorized() {
        RequestContext.set(new UserPrincipal(2L, "custom_user", "受限用户", "USER", "CUSTOM"));
        when(sysUserMapper.findPortIdsByUserId(2L)).thenReturn(List.of("P1", "P2"));

        assertDoesNotThrow(() -> accessPolicy.assertCanAccessAll(List.of("P1", "P2")));
        BizException forbidden = assertThrows(BizException.class,
                () -> accessPolicy.assertCanAccessAll(List.of("P1", "P9")));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());
        assertEquals("无权访问目标组合", forbidden.getMessage());
    }

    @Test
    void globalExceptionHandlerMapsQueryTimeoutTo504() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<Result<Void>> response =
                handler.handleUnexpected(new SQLTimeoutException("clickhouse timeout"));
        assertEquals(504, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals("QUERY_TIMEOUT", response.getBody().getCode());
    }

    private SysUser enabledUser(Long id, String username, String dataScope) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash(BCRYPT_HASH);
        user.setRealName("测试用户");
        user.setRoleCode("USER");
        user.setDataScope(dataScope);
        user.setStatus(1);
        return user;
    }
}
