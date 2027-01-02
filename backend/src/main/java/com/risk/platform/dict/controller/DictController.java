package com.risk.platform.dict.controller;

import com.risk.common.PageResult;
import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.auth.AdminAccessPolicy;
import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.dto.SaveDictRequest;
import com.risk.platform.dict.service.DictService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 数据字典接口：GET /api/meta/dicts（已登录）与 /api/admin/dicts/**（仅 ADMIN）。
 */
@RestController
public class DictController {

    private final DictService dictService;
    private final AdminAccessPolicy adminAccessPolicy;

    public DictController(DictService dictService, AdminAccessPolicy adminAccessPolicy) {
        this.dictService = dictService;
        this.adminAccessPolicy = adminAccessPolicy;
    }

    @GetMapping("/api/meta/dicts")
    public Result<List<DictGroupDto>> listDictGroups() {
        return Result.ok(dictService.listEnabledGroups());
    }

    @GetMapping("/api/admin/dicts")
    public Result<PageResult<DictItemDto>> pageDicts(
            @RequestParam(value = "dictType", required = false) String dictType,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(dictService.pageItems(dictType, page, size));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "新增字典")
    @PostMapping("/api/admin/dicts")
    public Result<DictItemDto> createDict(@Valid @RequestBody SaveDictRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(dictService.create(request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "修改字典")
    @PutMapping("/api/admin/dicts/{id}")
    public Result<DictItemDto> updateDict(@PathVariable("id") Long id,
                                          @Valid @RequestBody SaveDictRequest request) {
        adminAccessPolicy.assertAdmin();
        return Result.ok(dictService.update(id, request));
    }

    @AuditLog(category = AuditCategory.ADMIN_WRITE, action = "删除字典")
    @DeleteMapping("/api/admin/dicts/{id}")
    public Result<Void> deleteDict(@PathVariable("id") Long id) {
        adminAccessPolicy.assertAdmin();
        dictService.delete(id);
        return Result.ok();
    }
}
