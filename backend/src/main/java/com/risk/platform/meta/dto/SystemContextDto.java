package com.risk.platform.meta.dto;

import java.time.LocalDate;

/**
 * 系统运行上下文：当前平台日与默认日期区间天数。
 */
public class SystemContextDto {

    private LocalDate platformDate;
    private int defaultDateRangeDays;

    public SystemContextDto() {
    }

    public SystemContextDto(LocalDate platformDate, int defaultDateRangeDays) {
        this.platformDate = platformDate;
        this.defaultDateRangeDays = defaultDateRangeDays;
    }

    public LocalDate getPlatformDate() {
        return platformDate;
    }

    public void setPlatformDate(LocalDate platformDate) {
        this.platformDate = platformDate;
    }

    public int getDefaultDateRangeDays() {
        return defaultDateRangeDays;
    }

    public void setDefaultDateRangeDays(int defaultDateRangeDays) {
        this.defaultDateRangeDays = defaultDateRangeDays;
    }
}
