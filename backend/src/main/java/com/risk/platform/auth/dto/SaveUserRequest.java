package com.risk.platform.auth.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 新增/修改用户强类型入参：新增要求账号与密码，修改仅更新姓名、角色、启用状态与数据范围。
 */
public class SaveUserRequest {

    @Size(max = 64, message = "用户名长度不能超过 64")
    private String username;

    @Size(min = 6, max = 64, message = "密码长度需在 6 到 64 之间")
    private String password;

    @Size(max = 64, message = "姓名长度不能超过 64")
    private String realName;

    private String roleCode;

    private String dataScope;

    @Min(value = 0, message = "enabled 仅允许 0 或 1")
    @Max(value = 1, message = "enabled 仅允许 0 或 1")
    private Integer enabled;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getDataScope() {
        return dataScope;
    }

    public void setDataScope(String dataScope) {
        this.dataScope = dataScope;
    }

    public Integer getEnabled() {
        return enabled;
    }

    public void setEnabled(Integer enabled) {
        this.enabled = enabled;
    }
}
