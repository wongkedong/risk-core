package com.risk.platform.report.sync;

/**
 * 配置同步预检 Diff 状态：新增、有变更、无变更、校验失败。
 */
public enum ReportSyncStatus {

    NEW,
    CHANGED,
    UNCHANGED,
    INVALID
}
