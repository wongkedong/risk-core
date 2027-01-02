/** 管理端强类型定义：指标管理、CK 列探查、系统模板与字典管理（对齐后端 DTO）。 */

export interface CkTableInfoDto {
  tableName: string;
  label: string;
  entityGrain: string;
}

export interface CkColumnInfoDto {
  columnName: string;
  dataType: string;
  comment: string | null;
  registered: boolean;
}

export interface AdminMetricDto {
  metricCode: string;
  metricName: string;
  categoryCode: string;
  categoryName: string;
  sourceGroup: string;
  metricKind: string;
  sourceTable: string;
  sourceColumn: string;
  valueType: string;
  entityGrain: string;
  dictType: string | null;
  formatType: string;
  decimalPlaces: number;
  unit: string;
  trendCapable: number;
  description: string;
  status: number;
  moduleKeys: string[];
}

export interface SaveAdminMetricPayload {
  metricCode: string;
  metricName: string;
  categoryCode: string;
  categoryName: string;
  sourceGroup: string;
  metricKind: string;
  sourceTable: string;
  sourceColumn: string;
  valueType: string;
  entityGrain: string;
  dictType: string | null;
  formatType: string;
  decimalPlaces: number;
  unit: string;
  trendCapable: number;
  description: string;
  status: number;
  moduleKeys: string[];
}

export interface SaveSystemTemplatePayload {
  moduleKey: string;
  templateName: string;
  metricCodes: string[];
  trendMetricCodes: string[];
  isSystemDefault: number;
}

export interface AdminDictItemDto {
  id: number;
  dictType: string;
  dictCode: string;
  dictLabel: string;
  sortOrder: number;
  enabled: number;
  remark: string | null;
  updatedAt: string | null;
}

export interface AdminDictPageDto {
  items: AdminDictItemDto[];
  page: number;
  size: number;
  total: number;
}

export interface SaveAdminDictPayload {
  dictType: string;
  dictCode: string;
  dictLabel: string;
  sortOrder?: number | null;
  enabled?: number | null;
  remark?: string | null;
}
