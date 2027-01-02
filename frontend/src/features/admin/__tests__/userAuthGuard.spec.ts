import { describe, expect, it } from 'vitest';
import {
  auditCategoryLabel,
  canChangeUserRole,
  canToggleUserEnabled,
  formatAuditDuration,
  isSelfAccount,
  isSlowAudit,
} from '../userAuthGuard';

describe('features/admin/userAuthGuard 防自锁与慢查询高亮', () => {
  it('当前登录账号行禁用停用自己与降级自己', () => {
    expect(isSelfAccount(1, 1)).toBe(true);
    expect(isSelfAccount(2, 1)).toBe(false);
    expect(isSelfAccount(null, 1)).toBe(false);
    expect(canToggleUserEnabled({ id: 1 }, 1)).toBe(false);
    expect(canToggleUserEnabled({ id: 2 }, 1)).toBe(true);
    expect(canChangeUserRole({ id: 1 }, 1)).toBe(false);
    expect(canChangeUserRole({ id: 2 }, 1)).toBe(true);
  });

  it('慢查询在 3000ms 阈值处标记并带高亮文案', () => {
    expect(isSlowAudit(3000)).toBe(true);
    expect(isSlowAudit(3420)).toBe(true);
    expect(isSlowAudit(2999)).toBe(false);
    expect(isSlowAudit(null)).toBe(false);
    expect(formatAuditDuration(3420)).toBe('3,420 ms · 慢');
    expect(formatAuditDuration(120)).toBe('120 ms');
    expect(formatAuditDuration(null)).toBe('--');
  });

  it('审计分类中文标签映射', () => {
    expect(auditCategoryLabel('AUTH')).toBe('登录认证');
    expect(auditCategoryLabel('ADMIN_WRITE')).toBe('管理配置');
    expect(auditCategoryLabel('EXPORT')).toBe('全量导出');
    expect(auditCategoryLabel('QUERY')).toBe('业务查询');
    expect(auditCategoryLabel('UNKNOWN')).toBe('UNKNOWN');
  });
});
