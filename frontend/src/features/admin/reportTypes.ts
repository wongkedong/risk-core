/** 台账管理强类型定义：草稿、试运行/预览、版本快照与配置同步（对齐后端 Task 1/2 DTO）。 */

export type ReportDateMode = 'AS_OF_DATE' | 'DATE_RANGE';
export type ReportEnrichmentType = 'PORTFOLIO_NAME' | 'ASSET_BASIC';

export interface ReportFilterDef {
  filterKey: string;
  label: string;
  filterType: 'TEXT' | 'SELECT' | 'BOOLEAN' | string;
  dictType: string | null;
  required: boolean;
  defaultValue: string;
}

export interface ReportColumnDef {
  columnKey: string;
  title: string;
  formatType: string;
  decimalPlaces: number;
  dictType: string | null;
  visible: boolean;
}

export interface ReportMenuConfig {
  menuCode: string;
  menuName: string;
  menuType: string;
  groupKey: string;
  parentMenuKey: string;
  routePath: string;
  contextMode: string;
  permissionCode: string;
  sortOrder: number;
}

export interface InferredColumnDto {
  columnKey: string;
  sqlType: string;
  inferredFormatType: string;
  nullable: boolean;
  precision: number;
  scale: number;
}

export interface DryRunRow {
  values: string[];
}

export interface DryRunResultDto {
  columns: InferredColumnDto[];
  rows: DryRunRow[];
}

export interface AdminReportDto {
  reportCode: string;
  reportName: string;
  sqlTemplate: string;
  dateMode: ReportDateMode;
  enrichmentTypes: ReportEnrichmentType[];
  filters: ReportFilterDef[];
  columns: ReportColumnDef[];
  menuConfig: ReportMenuConfig;
  status: string;
  publishedVersionNo: number | null;
  lastDryRunHash: string | null;
  remark: string | null;
  updatedBy: string | null;
  updatedAt: string | null;
}

export interface ReportVersionDto {
  versionNo: number;
  reportCode: string;
  reportName: string;
  sqlTemplate: string;
  dateMode: ReportDateMode;
  enrichmentTypes: ReportEnrichmentType[];
  filters: ReportFilterDef[];
  columns: ReportColumnDef[];
  menuConfig: ReportMenuConfig;
  remark: string | null;
  publishedBy: string;
  publishedAt: string | null;
}

export interface SaveReportDraftRequest {
  reportCode: string;
  reportName: string;
  sqlTemplate: string;
  dateMode: ReportDateMode;
  enrichmentTypes: ReportEnrichmentType[];
  filters: ReportFilterDef[];
  columns: ReportColumnDef[];
  menuConfig: ReportMenuConfig;
  remark: string | null;
}

/** 配置同步（Task 2 接口预留，供 Task 6 复用）。 */
export type ReportSyncStatus = 'NEW' | 'CHANGED' | 'UNCHANGED' | 'INVALID';

export interface ReportFieldDiffDto {
  field: string;
  fieldLabel: string;
  oldValue: string | null;
  newValue: string | null;
}

export interface ReportPortableConfigDto {
  reportCode: string;
  reportName: string;
  sqlTemplate: string;
  dateMode: ReportDateMode;
  enrichmentTypes: string[];
  filters: ReportFilterDef[];
  columns: ReportColumnDef[];
  menuConfig: ReportMenuConfig;
  remark: string | null;
  sourceState: string | null;
}

export interface ReportSyncPackageDto {
  schemaVersion: string;
  exportedAt: string;
  reports: ReportPortableConfigDto[];
}

export interface ReportSyncExportRequest {
  reportCodes: string[];
}

export interface ReportSyncDiffItemDto {
  reportCode: string;
  reportName: string;
  status: ReportSyncStatus;
  validationErrors: string[];
  fieldDiffs: ReportFieldDiffDto[];
  oldSql: string | null;
  newSql: string | null;
}

export interface ReportSyncApplyRequest {
  selectedReportCodes: string[];
  reportPackage: ReportSyncPackageDto;
}

export interface ReportSyncApplyResultDto {
  appliedCount: number;
  createdCount: number;
  updatedCount: number;
  appliedReportCodes: string[];
}
