import { INVESTMENT_SECTION_LEDGER, getMenuGroups } from '@/core/navigation';
import type {
  AdminReportDto,
  ReportColumnDef,
  ReportDateMode,
  ReportEnrichmentType,
  ReportFilterDef,
  ReportMenuConfig,
  SaveReportDraftRequest,
} from './reportTypes';

export interface ReportEditorForm {
  reportCode: string;
  reportName: string;
  dateMode: ReportDateMode;
  enrichmentTypes: ReportEnrichmentType[];
  menuParentKey: string;
  menuName: string;
  sortOrder: number;
  remark: string;
  sqlTemplate: string;
  columns: ReportColumnDef[];
  filters: ReportFilterDef[];
}

export function createEmptyEditorForm(): ReportEditorForm {
  return {
    reportCode: '',
    reportName: '',
    dateMode: 'AS_OF_DATE',
    enrichmentTypes: ['PORTFOLIO_NAME', 'ASSET_BASIC'],
    menuParentKey: INVESTMENT_SECTION_LEDGER,
    menuName: '',
    sortOrder: 10,
    remark: '',
    sqlTemplate: '',
    columns: [],
    filters: [],
  };
}

export function toEditorForm(report: AdminReportDto | null): ReportEditorForm {
  if (!report) {
    return createEmptyEditorForm();
  }
  return {
    reportCode: report.reportCode,
    reportName: report.reportName,
    dateMode: report.dateMode,
    enrichmentTypes: [...(report.enrichmentTypes ?? [])],
    menuParentKey: report.menuConfig?.parentMenuKey ?? INVESTMENT_SECTION_LEDGER,
    menuName: report.menuConfig?.menuName ?? report.reportName,
    sortOrder: report.menuConfig?.sortOrder ?? 10,
    remark: report.remark ?? '',
    sqlTemplate: report.sqlTemplate,
    columns: (report.columns ?? []).map((column) => ({ ...column })),
    filters: (report.filters ?? []).map((filter) => ({ ...filter })),
  };
}

export function buildMenuConfig(
  form: ReportEditorForm,
  originalMenu: ReportMenuConfig | null,
): ReportMenuConfig {
  const code = form.reportCode.trim();
  return {
    menuCode: originalMenu?.menuCode || `report:${code}`,
    menuName: form.menuName.trim() || form.reportName.trim() || code,
    menuType: 'SQL_REPORT',
    groupKey: 'INVESTMENT_ANALYSIS',
    parentMenuKey: form.menuParentKey,
    routePath: originalMenu?.routePath || `/reports/${code}`,
    contextMode: 'portfolio-date',
    permissionCode: originalMenu?.permissionCode || `menu:report:${code}`,
    sortOrder: Number.isFinite(form.sortOrder) ? form.sortOrder : 10,
  };
}

export interface ReportMountOption {
  label: string;
  value: string;
}

export function buildMountOptions(): ReportMountOption[] {
  const invest = getMenuGroups().find((group) => group.key === 'invest');
  const sections = invest?.sections ?? [];
  return [...sections]
    .sort((left, right) => {
      if (left.key === INVESTMENT_SECTION_LEDGER) return -1;
      if (right.key === INVESTMENT_SECTION_LEDGER) return 1;
      return 0;
    })
    .map((section) => ({ label: section.label, value: section.key }));
}

export function previewPermissionCode(
  originalMenu: ReportMenuConfig | null,
  reportCode: string,
): string {
  return originalMenu?.permissionCode
    || `menu:report:${reportCode.trim() || '<reportCode>'}`;
}

export function previewRoutePath(
  originalMenu: ReportMenuConfig | null,
  reportCode: string,
): string {
  return originalMenu?.routePath || `/reports/${reportCode.trim() || '<reportCode>'}`;
}

export function buildReportPayload(
  form: ReportEditorForm,
  originalMenu: ReportMenuConfig | null,
): SaveReportDraftRequest {
  const trimmedRemark = form.remark.trim();
  return {
    reportCode: form.reportCode.trim(),
    reportName: form.reportName.trim(),
    sqlTemplate: form.sqlTemplate.trim(),
    dateMode: form.dateMode,
    enrichmentTypes: [...form.enrichmentTypes],
    filters: form.filters.map((filter) => ({ ...filter })),
    columns: form.columns.map((column) => ({ ...column })),
    menuConfig: buildMenuConfig(form, originalMenu),
    remark: trimmedRemark ? trimmedRemark : null,
  };
}
