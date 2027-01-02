import { http } from '@/core/http';
import type {
  AdminReportDto,
  DryRunResultDto,
  ReportSyncApplyRequest,
  ReportSyncApplyResultDto,
  ReportSyncDiffItemDto,
  ReportSyncExportRequest,
  ReportSyncPackageDto,
  ReportVersionDto,
  SaveReportDraftRequest,
} from './reportTypes';

/** 管理端台账草稿 CRUD。 */
export function fetchAdminReports(): Promise<AdminReportDto[] | null> {
  return http.get<AdminReportDto[] | null>('/admin/reports');
}

export function fetchAdminReport(reportCode: string): Promise<AdminReportDto | null> {
  return http.get<AdminReportDto | null>(`/admin/reports/${encodeURIComponent(reportCode)}`);
}

export function createAdminReport(payload: SaveReportDraftRequest): Promise<AdminReportDto | null> {
  return http.post<AdminReportDto | null>('/admin/reports', payload);
}

export function updateAdminReport(
  reportCode: string,
  payload: SaveReportDraftRequest,
): Promise<AdminReportDto | null> {
  return http.put<AdminReportDto | null>(`/admin/reports/${encodeURIComponent(reportCode)}`, payload);
}

export function deleteAdminReport(reportCode: string): Promise<void> {
  return http.delete<void>(`/admin/reports/${encodeURIComponent(reportCode)}`);
}

/** 试运行校验（LIMIT 5）与列推演。 */
export function dryRunAdminReport(reportCode: string): Promise<DryRunResultDto | null> {
  return http.post<DryRunResultDto | null>(
    `/admin/reports/${encodeURIComponent(reportCode)}/dry-run`,
  );
}

/** 发布、下线与不可变快照版本历史。 */
export function publishAdminReport(reportCode: string): Promise<AdminReportDto | null> {
  return http.post<AdminReportDto | null>(
    `/admin/reports/${encodeURIComponent(reportCode)}/publish`,
  );
}

export function disableAdminReport(reportCode: string): Promise<AdminReportDto | null> {
  return http.post<AdminReportDto | null>(
    `/admin/reports/${encodeURIComponent(reportCode)}/disable`,
  );
}

export function fetchReportVersions(reportCode: string): Promise<ReportVersionDto[] | null> {
  return http.get<ReportVersionDto[] | null>(
    `/admin/reports/${encodeURIComponent(reportCode)}/versions`,
  );
}

export function rollbackAdminReport(
  reportCode: string,
  versionNo: number,
): Promise<AdminReportDto | null> {
  return http.post<AdminReportDto | null>(
    `/admin/reports/${encodeURIComponent(reportCode)}/rollback/${versionNo}`,
  );
}

/** 配置同步：导出、目标环境无副作用预检 Diff 与选择性导入草稿（Task 6 复用）。 */
export function exportReportSync(reportCodes: string[]): Promise<ReportSyncPackageDto | null> {
  const payload: ReportSyncExportRequest = { reportCodes };
  return http.post<ReportSyncPackageDto | null>('/admin/reports/sync/export', payload);
}

export function previewReportSync(
  reportPackage: ReportSyncPackageDto,
): Promise<ReportSyncDiffItemDto[] | null> {
  return http.post<ReportSyncDiffItemDto[] | null>('/admin/reports/sync/preview', reportPackage);
}

export function applyReportSync(
  request: ReportSyncApplyRequest,
): Promise<ReportSyncApplyResultDto | null> {
  return http.post<ReportSyncApplyResultDto | null>('/admin/reports/sync/apply', request);
}
