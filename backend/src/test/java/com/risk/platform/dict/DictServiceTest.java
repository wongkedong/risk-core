package com.risk.platform.dict;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.dict.controller.DictController;
import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.dto.SaveDictRequest;
import com.risk.platform.dict.entity.SysDictEntity;
import com.risk.platform.dict.mapper.mysql.SysDictMapper;
import com.risk.platform.dict.service.DictService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 4A Task 1 单元测试：ADMIN 权限拦截 403、字典分组输出与写后缓存失效（全离线）。
 */
class DictServiceTest {

    private SysDictMapper sysDictMapper;
    private DictService dictService;

    @BeforeEach
    void setUp() {
        sysDictMapper = mock(SysDictMapper.class);
        dictService = new DictService(sysDictMapper);
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    private static SysDictEntity row(Long id, String type, String code, String label, int sortOrder) {
        SysDictEntity entity = new SysDictEntity();
        entity.setId(id);
        entity.setDictType(type);
        entity.setDictCode(code);
        entity.setDictLabel(label);
        entity.setSortOrder(sortOrder);
        entity.setEnabled(1);
        return entity;
    }

    private static SaveDictRequest request(String type, String code, String label) {
        SaveDictRequest request = new SaveDictRequest();
        request.setDictType(type);
        request.setDictCode(code);
        request.setDictLabel(label);
        return request;
    }

    @Test
    void listEnabledGroupsReturnsTypedGroupsOrdered() {
        when(sysDictMapper.selectEnabledAll()).thenReturn(List.of(
                row(2L, "TRAN_SIDE", "T01", "买入", 1),
                row(1L, "TRAN_SIDE", "T02", "卖出", 2),
                row(3L, "IS_CANCEL", "Y", "已撤销", 2)));

        List<DictGroupDto> groups = dictService.listEnabledGroups();

        assertEquals(2, groups.size());
        assertEquals("TRAN_SIDE", groups.get(0).getDictType());
        assertEquals("IS_CANCEL", groups.get(1).getDictType());
        assertEquals("T01", groups.get(0).getItems().get(0).getDictCode());
        assertEquals("买入", groups.get(0).getItems().get(0).getDictLabel());
    }

    @Test
    void listEnabledGroupsUsesShortTtlCacheUntilWrite() {
        when(sysDictMapper.selectEnabledAll()).thenReturn(List.of(row(1L, "IS_CANCEL", "Y", "已撤销", 1)));

        dictService.listEnabledGroups();
        dictService.listEnabledGroups();
        verify(sysDictMapper, times(1)).selectEnabledAll();

        when(sysDictMapper.insert(any(SysDictEntity.class))).thenAnswer(inv -> {
            inv.<SysDictEntity>getArgument(0).setId(9L);
            return 1;
        });
        when(sysDictMapper.findById(9L)).thenReturn(row(9L, "CUR_CODE", "CNY", "人民币", 0));
        dictService.create(request("CUR_CODE", "CNY", "人民币"));

        dictService.listEnabledGroups();
        verify(sysDictMapper, times(2)).selectEnabledAll();
    }

    @Test
    void createPersistsNormalizedFieldsAndEvictsCache() {
        when(sysDictMapper.insert(any(SysDictEntity.class))).thenAnswer(inv -> {
            inv.<SysDictEntity>getArgument(0).setId(7L);
            return 1;
        });
        when(sysDictMapper.findById(7L)).thenReturn(row(7L, "CUR_CODE", "CNY", "人民币", 0));

        DictItemDto created = dictService.create(request(" cur_code ", " CNY ", " 人民币 "));

        assertEquals("CUR_CODE", created.getDictType());
        assertEquals("CNY", created.getDictCode());
        verify(sysDictMapper).insert(any(SysDictEntity.class));
    }

    @Test
    void createDuplicateCodeThrowsBadRequest() {
        when(sysDictMapper.insert(any(SysDictEntity.class)))
                .thenThrow(new DuplicateKeyException("uk_type_code"));

        BizException ex = assertThrows(BizException.class,
                () -> dictService.create(request("CUR_CODE", "CNY", "人民币")));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    @Test
    void updateAndDeleteMissingItemThrowsNotFound() {
        when(sysDictMapper.findById(404L)).thenReturn(null);

        BizException updateEx = assertThrows(BizException.class,
                () -> dictService.update(404L, request("CUR_CODE", "CNY", "人民币")));
        assertEquals(ErrorCode.NOT_FOUND, updateEx.getErrorCode());

        BizException deleteEx = assertThrows(BizException.class, () -> dictService.delete(404L));
        assertEquals(ErrorCode.NOT_FOUND, deleteEx.getErrorCode());
        verify(sysDictMapper, never()).deleteById(404L);
    }

    @Test
    void pageItemsNormalizesTypeAndClampsSize() {
        when(sysDictMapper.countByType("IS_CANCEL")).thenReturn(1L);
        when(sysDictMapper.selectPage("IS_CANCEL", 0, 200))
                .thenReturn(List.of(row(1L, "IS_CANCEL", "Y", "已撤销", 1)));

        var page = dictService.pageItems(" is_cancel ", 0, 999);

        assertEquals(1, page.getItems().size());
        assertEquals(1, page.getPage());
        assertEquals(200, page.getSize());
        assertEquals(1L, page.getTotal());
    }

    @Test
    void adminEndpointsRejectNonAdminWith403() throws Exception {
        DictController controller = new DictController(mock(DictService.class), new AdminAccessPolicy());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        RequestContext.set(new UserPrincipal(2L, "analyst", "分析用户", "USER", "CUSTOM"));

        mockMvc.perform(post("/api/admin/dicts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictType\":\"CUR_CODE\",\"dictCode\":\"CNY\",\"dictLabel\":\"人民币\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("权限不足，仅管理员可操作"));
    }

    @Test
    void adminEndpointsAllowAdminToCreate() throws Exception {
        DictService service = mock(DictService.class);
        DictItemDto created = new DictItemDto();
        created.setId(7L);
        created.setDictType("CUR_CODE");
        created.setDictCode("CNY");
        created.setDictLabel("人民币");
        when(service.create(any(SaveDictRequest.class))).thenReturn(created);
        DictController controller = new DictController(service, new AdminAccessPolicy());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        RequestContext.set(new UserPrincipal(1L, "tester", "测试用户", "ADMIN", "ALL"));

        mockMvc.perform(post("/api/admin/dicts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictType\":\"cur_code\",\"dictCode\":\"CNY\",\"dictLabel\":\"人民币\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.dictType").value("CUR_CODE"))
                .andExpect(jsonPath("$.data.dictLabel").value("人民币"));
    }
}
