import type { AdminUserDto } from './types';

/** 慢查询阈值：与后端 is_slow（durationMs >= 3000）保持一致。 */
export const SLOW_AUDIT_THRESHOLD_MS = 3000;

export const AUDIT_CATEGORY_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'AUTH', label: '登录认证' },
  { value: 'ADMIN_WRITE', label: '管理配置' },
  { value: 'EXPORT', label: '全量导出' },
  { value: 'QUERY', label: '业务查询' },
] as const;

export interface AccountTarget {
  id: number;
  roleCode?: string;
  enabled?: number;
}

/** 判断是否操作当前登录账号自身（防自锁防呆）。 */
export function isSelfAccount(
  targetUserId: number | null | undefined,
  currentUserId: number | null | undefined,
): boolean {
  return typeof targetUserId === 'number'
    && typeof currentUserId === 'number'
    && targetUserId === currentUserId;
}

/** 当前管理员行禁用「停用自己」操作。 */
export function canToggleUserEnabled(
  target: AccountTarget | Pick<AdminUserDto, 'id'>,
  currentUserId: number | null | undefined,
): boolean {
  return !isSelfAccount(target.id, currentUserId);
}

/** 当前管理员行禁用「降级自己 / 修改自身角色」下拉。 */
export function canChangeUserRole(
  target: AccountTarget | Pick<AdminUserDto, 'id'>,
  currentUserId: number | null | undefined,
): boolean {
  return !isSelfAccount(target.id, currentUserId);
}

export function isSlowAudit(durationMs: number | null | undefined): boolean {
  return typeof durationMs === 'number'
    && Number.isFinite(durationMs)
    && durationMs >= SLOW_AUDIT_THRESHOLD_MS;
}

/** 耗时展示：千分位毫秒，慢查询追加「· 慢」醒目标记。 */
export function formatAuditDuration(durationMs: number | null | undefined): string {
  if (typeof durationMs !== 'number' || !Number.isFinite(durationMs)) {
    return '--';
  }
  const value = Math.max(0, Math.round(durationMs));
  const formatted = value.toLocaleString('en-US');
  return isSlowAudit(value) ? `${formatted} ms · 慢` : `${formatted} ms`;
}

export function auditCategoryLabel(category: string | null | undefined): string {
  if (!category) {
    return '--';
  }
  const matched = AUDIT_CATEGORY_OPTIONS.find((option) => option.value === category);
  return matched ? matched.label : category;
}

export function formatAuditTime(createdAt: string | null | undefined): string {
  if (!createdAt) {
    return '--';
  }
  return createdAt.replace('T', ' ').slice(0, 19);
}
