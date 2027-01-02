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

/** 管理端用户列表项（对齐后端 AdminUserDto，不含密码哈希）。 */
export interface AdminUserDto {
  id: number;
  username: string;
  realName: string | null;
  roleCode: string;
  dataScope: string;
  enabled: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface AdminUserPageDto {
  items: AdminUserDto[];
  page: number;
  size: number;
  total: number;
}

export interface AdminUserQueryParams {
  keyword?: string;
  roleCode?: string;
  enabled?: number;
  page: number;
  size: number;
}

export interface CreateAdminUserPayload {
  username: string;
  password: string;
  realName: string | null;
  roleCode: string;
  dataScope: string;
  enabled: number;
}

export interface UpdateAdminUserPayload {
  realName: string | null;
  roleCode: string;
  dataScope: string;
  enabled: number;
}

export interface ResetUserPasswordPayload {
  password: string;
}

/** 用户组合授权查询响应与保存入参（对齐后端 UserPortfolioAuthRequest）。 */
export interface UserPortfolioAuthDto {
  dataScope: string;
  portIds: string[];
}

export interface PortfolioOptionDto {
  portId: string;
  portName: string | null;
}

/** 操作审计日志列表项（对齐后端 AuditLogDto）。 */
export interface AdminAuditLogDto {
  id: number;
  username: string | null;
  category: string;
  action: string;
  paramsSummary: string | null;
  durationMs: number | null;
  isSlow: boolean;
  status: string;
  errorSummary: string | null;
  createdAt: string | null;
}

export interface AdminAuditLogPageDto {
  items: AdminAuditLogDto[];
  page: number;
  size: number;
  total: number;
}

export interface AuditLogQueryParams {
  startTime?: string;
  endTime?: string;
  username?: string;
  category?: string;
  onlySlow: boolean;
  onlyFailed: boolean;
  page: number;
  size: number;
}
