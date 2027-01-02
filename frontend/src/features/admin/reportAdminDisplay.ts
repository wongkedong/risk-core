import type { AdminReportDto } from './reportTypes';

const REPORT_STATUS_LABELS: Record<string, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  DISABLED: '已下线',
};

const REPORT_STATUS_TAGS: Record<string, 'info' | 'success' | 'warning'> = {
  DRAFT: 'info',
  PUBLISHED: 'success',
  DISABLED: 'warning',
};

const DATE_MODE_LABELS: Record<string, string> = {
  AS_OF_DATE: '截面日',
  DATE_RANGE: '日期区间',
};

const PARENT_MENU_LABELS: Record<string, string> = {
  'ledger-reports': '台账报表',
  'portfolio-analysis': '组合分析',
};

export function reportStatusLabel(status: string): string {
  return REPORT_STATUS_LABELS[status] ?? status;
}

export function reportStatusTag(status: string): 'info' | 'success' | 'warning' {
  return REPORT_STATUS_TAGS[status] ?? 'info';
}

export function reportDateModeLabel(mode: string): string {
  return DATE_MODE_LABELS[mode] ?? mode;
}

export function reportMountLabel(report: AdminReportDto): string {
  const parent = report.menuConfig?.parentMenuKey ?? '';
  const parentLabel = PARENT_MENU_LABELS[parent] ?? (parent || '--');
  const menuName = report.menuConfig?.menuName || report.reportName;
  return `${parentLabel} / ${menuName}`;
}

export function formatReportTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '--';
}
