import { http } from '@/core/http';
import type { MetricTemplateDto } from '@/core/metricGrouping';
import type {
  AdminDictPageDto,
  AdminDictItemDto,
  AdminMetricDto,
  CkColumnInfoDto,
  CkTableInfoDto,
  SaveAdminDictPayload,
  SaveAdminMetricPayload,
  SaveSystemTemplatePayload,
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
