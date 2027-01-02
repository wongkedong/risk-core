import type { ReportSyncStatus } from './reportTypes';

export type ReportSyncTagType = 'success' | 'warning' | 'info' | 'danger';

const REPORT_SYNC_STATUS_LABELS: Record<ReportSyncStatus, string> = {
  NEW: '新增 NEW',
  CHANGED: '有变更 CHANGED',
  UNCHANGED: '无变更 UNCHANGED',
  INVALID: '校验失败 INVALID',
};

const REPORT_SYNC_STATUS_TAGS: Record<ReportSyncStatus, ReportSyncTagType> = {
  NEW: 'success',
  CHANGED: 'warning',
  UNCHANGED: 'info',
  INVALID: 'danger',
};

export function reportSyncStatusLabel(status: ReportSyncStatus): string {
  return REPORT_SYNC_STATUS_LABELS[status] ?? status;
}

export function reportSyncStatusTagType(status: ReportSyncStatus): ReportSyncTagType {
  return REPORT_SYNC_STATUS_TAGS[status] ?? 'info';
}
