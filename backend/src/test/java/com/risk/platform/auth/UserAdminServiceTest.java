package com.risk.platform.auth;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.controller.UserAdminController;
import com.risk.platform.auth.dto.AdminUserDto;
import com.risk.platform.auth.dto.ResetPasswordRequest;
import com.risk.platform.auth.dto.SaveUserRequest;
import com.risk.platform.auth.dto.UserPortfolioAuthRequest;
import com.risk.platform.auth.entity.SysUser;
import com.risk.platform.auth.mapper.mysql.SysUserMapper;
import com.risk.platform.auth.mapper.mysql.UserAdminMapper;
import com.risk.platform.auth.service.DbPortfolioAccessPolicy;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.auth.service.UserAdminService;
import com.risk.platform.config.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 4B Task 1 单元测试：防自锁、末位管理员拦截、默认数据范围与授权缓存即时失效。
 */
class UserAdminServiceTest {

    private UserAdminMapper userAdminMapper;
    private PortfolioAccessPolicy accessPolicy;
    private UserAdminService service;

    @BeforeEach
    void setUp() {
        userAdminMapper = mock(UserAdminMapper.class);
        accessPolicy = mock(PortfolioAccessPolicy.class);
        service = new UserAdminService(userAdminMapper, accessPolicy);
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    private static SysUser user(Long id, String username, String role, String scope, int enabled) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName("测试用户");
        user.setPasswordHash("$2a$10$existingHash");
        user.setRoleCode(role);
        user.setDataScope(scope);
        user.setEnabled(enabled);
        user.setStatus(enabled);
        return user;
    }

    private static SaveUserRequest createRequest(String username, String role, String scope) {
        SaveUserRequest request = new SaveUserRequest();
        request.setUsername(username);
        request.setPassword("Risk@123456");
        request.setRealName("新用户");
        request.setRoleCode(role);
        request.setDataScope(scope);
        return request;
    }

    @Test
    void disableSelfIsRejectedWithBadRequest() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        SysUser self = user(1L, "tester", "ADMIN", "ALL", 1);
        when(userAdminMapper.findById(1L)).thenReturn(self);
        SaveUserRequest request = new SaveUserRequest();
        request.setEnabled(0);

        BizException ex = assertThrows(BizException.class, () -> service.updateUser(1L, request));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("不可禁用或降级当前登录账号", ex.getMessage());
        verify(userAdminMapper, never()).updateUser(any());
    }

    @Test
    void demoteSelfIsRejectedWithBadRequest() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(userAdminMapper.findById(1L)).thenReturn(user(1L, "tester", "ADMIN", "ALL", 1));
        SaveUserRequest request = new SaveUserRequest();
        request.setRoleCode("USER");
        request.setEnabled(1);

        BizException ex = assertThrows(BizException.class, () -> service.updateUser(1L, request));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("不可禁用或降级当前登录账号", ex.getMessage());
    }

    @Test
    void disablingLastEnabledAdminIsRejected() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(userAdminMapper.findById(2L)).thenReturn(user(2L, "admin2", "ADMIN", "ALL", 1));
        when(userAdminMapper.countEnabledAdmins()).thenReturn(1L);
        SaveUserRequest request = new SaveUserRequest();
        request.setEnabled(0);

        BizException ex = assertThrows(BizException.class, () -> service.updateUser(2L, request));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("系统至少保留一个启用中的管理员账号", ex.getMessage());
        verify(userAdminMapper, never()).updateUser(any());
    }

    @Test
    void demotingLastEnabledAdminIsRejected() {
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        when(userAdminMapper.findById(2L)).thenReturn(user(2L, "admin2", "ADMIN", "ALL", 1));
        when(userAdminMapper.countEnabledAdmins()).thenReturn(1L);
        SaveUserRequest request = new SaveUserRequest();
        request.setRoleCode("USER");
        request.setEnabled(1);

        BizException ex = assertThrows(BizException.class, () -> service.updateUser(2L, request));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("系统至少保留一个启用中的管理员账号", ex.getMessage());
    }

    @Test
    void createUserDefaultsScopeByRoleAndHashesPassword() {
        when(userAdminMapper.insertUser(any(SysUser.class))).thenAnswer(inv -> {
            inv.<SysUser>getArgument(0).setId(10L);
            return 1;
        });

        AdminUserDto admin = service.createUser(createRequest("newadmin", "ADMIN", null));
        AdminUserDto analyst = service.createUser(createRequest("newuser", "USER", null));

        assertEquals("ALL", admin.getDataScope());
        assertEquals("ASSIGNED", analyst.getDataScope());
        assertEquals(1, admin.getEnabled());
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userAdminMapper, org.mockito.Mockito.times(2)).insertUser(captor.capture());
        SysUser persisted = captor.getAllValues().get(0);
        assertNotEquals("Risk@123456", persisted.getPasswordHash());
        assertTrue(persisted.getPasswordHash().startsWith("$2"));
        assertEquals(persisted.getStatus(), persisted.getEnabled());
    }

    @Test
    void createUserHonorsExplicitAllScopeForUser() {
        when(userAdminMapper.insertUser(any(SysUser.class))).thenReturn(1);

        AdminUserDto created = service.createUser(createRequest("poweruser", "USER", "ALL"));

        assertEquals("ALL", created.getDataScope());
        assertEquals("USER", created.getRoleCode());
    }

    @Test
    void resetPasswordHashesSecretAndEvictsCache() {
        when(userAdminMapper.findById(2L)).thenReturn(user(2L, "analyst", "USER", "ASSIGNED", 1));
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setPassword("NewRisk@123");

        service.resetPassword(2L, request);

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(userAdminMapper).updatePassword(eq(2L), hashCaptor.capture());
        assertNotEquals("NewRisk@123", hashCaptor.getValue());
        assertTrue(hashCaptor.getValue().startsWith("$2"));
        verify(accessPolicy).evictUserCache(2L);
    }

    @Test
    void pageUsersReturnsTypedDtoWithoutPasswordHashField() throws Exception {
        when(userAdminMapper.countUsers("ana", "USER", 1)).thenReturn(1L);
        when(userAdminMapper.selectUsers("ana", "USER", 1, 0, 200))
                .thenReturn(List.of(user(2L, "analyst", "USER", "ASSIGNED", 1)));

        PageResult<AdminUserDto> page = service.pageUsers(" ana ", "user", 1, 0, 999);

        assertEquals(1, page.getItems().size());
        assertEquals("analyst", page.getItems().get(0).getUsername());
        assertEquals("ASSIGNED", page.getItems().get(0).getDataScope());
        assertEquals(200, page.getSize());
    }

    @Test
    void portfolioAuthorizationUpdateImmediatelyEvictsPolicyCache() {
        List<String> authorized = new ArrayList<>(List.of("P001", "P002"));
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.findPortIdsByUserId(2L)).thenAnswer(inv -> List.copyOf(authorized));
        when(userAdminMapper.findById(2L)).thenReturn(user(2L, "analyst", "USER", "ASSIGNED", 1));
        when(userAdminMapper.findPortIdsByUserId(2L)).thenAnswer(inv -> List.copyOf(authorized));
        doAnswer(inv -> {
            authorized.clear();
            return 1;
        }).when(userAdminMapper).deleteUserPortfolios(2L);
        doAnswer(inv -> {
            authorized.add(inv.getArgument(1));
            return 1;
        }).when(userAdminMapper).insertUserPortfolio(eq(2L), anyString());
        DbPortfolioAccessPolicy realPolicy = new DbPortfolioAccessPolicy(sysUserMapper);
        UserAdminService realService = new UserAdminService(userAdminMapper, realPolicy);

        RequestContext.set(new UserPrincipal(2L, "analyst", "分析用户", "USER", "ASSIGNED"));
        realPolicy.assertReadable("P002");

        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));
        UserPortfolioAuthRequest request = new UserPortfolioAuthRequest();
        request.setDataScope("ASSIGNED");
        request.setPortIds(List.of("P001", " P001 "));
        UserPortfolioAuthRequest saved = realService.saveUserPortfolios(2L, request);
        assertEquals(List.of("P001"), saved.getPortIds());

        RequestContext.set(new UserPrincipal(2L, "analyst", "分析用户", "USER", "ASSIGNED"));
        BizException forbidden = assertThrows(BizException.class,
                () -> realPolicy.assertReadable("P002"));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());
        realPolicy.assertReadable("P001");
        verify(sysUserMapper, org.mockito.Mockito.times(2)).findPortIdsByUserId(2L);
    }

    @Test
    void adminEndpointsRejectNonAdminWith403() throws Exception {
        UserAdminController controller = new UserAdminController(service, new AdminAccessPolicy());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        RequestContext.set(new UserPrincipal(2L, "analyst", "分析用户", "USER", "ASSIGNED"));

        mockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"u1\",\"password\":\"Risk@123456\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verify(userAdminMapper, never()).insertUser(any());
    }
}
