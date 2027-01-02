import { http } from '@/core/http';
import type { MetricTemplateDto } from '@/core/metricGrouping';
import type {
  AdminAuditLogPageDto,
  AdminDictPageDto,
  AdminDictItemDto,
  AdminMetricDto,
  AdminUserDto,
  AdminUserPageDto,
  AdminUserQueryParams,
  AuditLogQueryParams,
  CkColumnInfoDto,
  CkTableInfoDto,
  CreateAdminUserPayload,
  PortfolioOptionDto,
  ResetUserPasswordPayload,
  SaveAdminDictPayload,
  SaveAdminMetricPayload,
  SaveSystemTemplatePayload,
  UpdateAdminUserPayload,
  UserPortfolioAuthDto,
} from './types';

/** 指标库管理：CK 表白名单与物理列探查。 */
export function fetchCkTables(): Promise<CkTableInfoDto[]> {
  return http.get<CkTableInfoDto[]>('/admin/metrics/ck-tables');
}

export function fetchCkTableColumns(tableName: string): Promise<CkColumnInfoDto[]> {
  return http.get<CkColumnInfoDto[]>(`/admin/metrics/ck-tables/${tableName}/columns`);
}

/** 指标库管理：全量指标 CRUD。 */
export function fetchAdminMetrics(): Promise<AdminMetricDto[]> {
  return http.get<AdminMetricDto[]>('/admin/metrics');
}

export function createAdminMetric(payload: SaveAdminMetricPayload): Promise<AdminMetricDto> {
  return http.post<AdminMetricDto>('/admin/metrics', payload);
}

export function updateAdminMetric(
  metricCode: string,
  payload: SaveAdminMetricPayload,
): Promise<AdminMetricDto> {
  return http.put<AdminMetricDto>(`/admin/metrics/${metricCode}`, payload);
}

export function deleteAdminMetric(metricCode: string): Promise<void> {
  return http.delete<void>(`/admin/metrics/${metricCode}`);
}

/** 系统模板管理：SYSTEM 预置模板 CRUD。 */
export function fetchSystemTemplates(moduleKey: string): Promise<MetricTemplateDto[]> {
  return http.get<MetricTemplateDto[]>('/admin/system-templates', { params: { moduleKey } });
}

export function createSystemTemplate(payload: SaveSystemTemplatePayload): Promise<MetricTemplateDto> {
  return http.post<MetricTemplateDto>('/admin/system-templates', payload);
}

export function updateSystemTemplate(
  id: number,
  payload: SaveSystemTemplatePayload,
): Promise<MetricTemplateDto> {
  return http.put<MetricTemplateDto>(`/admin/system-templates/${id}`, payload);
}

export function deleteSystemTemplate(id: number): Promise<void> {
  return http.delete<void>(`/admin/system-templates/${id}`);
}

/** 数据字典管理（Task 5 页面消费，接口层先行闭环）。 */
export function fetchAdminDicts(
  dictType: string | null,
  page: number,
  size: number,
): Promise<AdminDictPageDto> {
  return http.get<AdminDictPageDto>('/admin/dicts', {
    params: dictType ? { dictType, page, size } : { page, size },
  });
}

export function createAdminDict(payload: SaveAdminDictPayload): Promise<AdminDictItemDto> {
  return http.post<AdminDictItemDto>('/admin/dicts', payload);
}

export function updateAdminDict(id: number, payload: SaveAdminDictPayload): Promise<AdminDictItemDto> {
  return http.put<AdminDictItemDto>(`/admin/dicts/${id}`, payload);
}

export function deleteAdminDict(id: number): Promise<void> {
  return http.delete<void>(`/admin/dicts/${id}`);
}

/** 用户与组合授权：用户分页查询与 CRUD。 */
function toUserQuery(params: AdminUserQueryParams): Record<string, string | number> {
  const query: Record<string, string | number> = { page: params.page, size: params.size };
  if (params.keyword && params.keyword.trim()) {
    query.keyword = params.keyword.trim();
  }
  if (params.roleCode) {
    query.roleCode = params.roleCode;
  }
  if (typeof params.enabled === 'number') {
    query.enabled = params.enabled;
  }
  return query;
}

export function fetchAdminUsers(params: AdminUserQueryParams): Promise<AdminUserPageDto> {
  return http.get<AdminUserPageDto>('/admin/users', { params: toUserQuery(params) });
}

export function createAdminUser(payload: CreateAdminUserPayload): Promise<AdminUserDto> {
  return http.post<AdminUserDto>('/admin/users', payload);
}

export function updateAdminUser(
  id: number,
  payload: UpdateAdminUserPayload,
): Promise<AdminUserDto> {
  return http.put<AdminUserDto>(`/admin/users/${id}`, payload);
}

export function resetAdminUserPassword(
  id: number,
  payload: ResetUserPasswordPayload,
): Promise<void> {
  return http.put<void>(`/admin/users/${id}/reset-password`, payload);
}

/** 用户组合授权：查询与覆盖保存授权组合。 */
export function fetchUserPortfolios(id: number): Promise<UserPortfolioAuthDto> {
  return http.get<UserPortfolioAuthDto>(`/admin/users/${id}/portfolios`);
}

export function saveUserPortfolios(
  id: number,
  payload: UserPortfolioAuthDto,
): Promise<UserPortfolioAuthDto> {
  return http.put<UserPortfolioAuthDto>(`/admin/users/${id}/portfolios`, payload);
}

/** 授权抽屉的可选组合主数据（当前登录管理员可见组合）。 */
export function fetchPortfolioOptions(): Promise<PortfolioOptionDto[]> {
  return http.get<PortfolioOptionDto[]>('/meta/portfolios');
}

/** 操作审计日志只读分页查询。 */
function toAuditQuery(params: AuditLogQueryParams): Record<string, string | number | boolean> {
  const query: Record<string, string | number | boolean> = {
    page: params.page,
    size: params.size,
    onlySlow: params.onlySlow,
    onlyFailed: params.onlyFailed,
  };
  if (params.startTime) query.startTime = params.startTime;
  if (params.endTime) query.endTime = params.endTime;
  if (params.username && params.username.trim()) query.username = params.username.trim();
  if (params.category) query.category = params.category;
  return query;
}

export function fetchAdminAuditLogs(params: AuditLogQueryParams): Promise<AdminAuditLogPageDto> {
  return http.get<AdminAuditLogPageDto>('/admin/audit-logs', { params: toAuditQuery(params) });
}
