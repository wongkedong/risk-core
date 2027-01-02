package com.risk.platform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 组合授权查询响应与保存入参（dataScope: ALL/ASSIGNED，portIds 为显式授权组合列表）。
 */
public class UserPortfolioAuthRequest {

    @NotBlank(message = "数据范围不能为空")
    private String dataScope;

    @Size(max = 500, message = "授权组合数量不能超过 500")
    private List<String> portIds;

    public String getDataScope() {
        return dataScope;
    }

    public void setDataScope(String dataScope) {
        this.dataScope = dataScope;
    }

    public List<String> getPortIds() {
        return portIds;
    }

    public void setPortIds(List<String> portIds) {
        this.portIds = portIds;
    }
}
