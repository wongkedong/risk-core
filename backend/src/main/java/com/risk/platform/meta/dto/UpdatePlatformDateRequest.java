package com.risk.platform.meta.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * 平台日更新请求入参。
 */
public class UpdatePlatformDateRequest {

    @NotNull(message = "平台日不能为空")
    private LocalDate platformDate;

    public LocalDate getPlatformDate() {
        return platformDate;
    }

    public void setPlatformDate(LocalDate platformDate) {
        this.platformDate = platformDate;
    }
}
