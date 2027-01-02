package com.risk.platform.audit;

/**
 * 审计动作分类：认证、管理端写操作、全量导出与业务查询。
 */
public enum AuditCategory {
    AUTH,
    ADMIN_WRITE,
    EXPORT,
    QUERY
}
