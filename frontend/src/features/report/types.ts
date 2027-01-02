import type {
  DynamicReportMenu,
  ReportMenuFilterDef,
} from '@/core/navigation';

/** 后端 GET /api/reports/menus 响应项（统一菜单定义）。 */
export type UnifiedReportMenuDto = DynamicReportMenu;

/** 筛选元数据（与后端 ReportFilterDef 对齐）。 */
export type ReportFilterDef = ReportMenuFilterDef;

/** 单次查询筛选参数（filterKey 必须命中筛选元数据白名单）。 */
export interface ReportFilterParam {
  filterKey: string;
  value: string;
}

/** 输出列元数据（与后端 TabularColumnMeta 对齐）。 */
export interface TabularColumnMeta {
  columnKey: string;
  title: string;
  formatType: string;
  decimalPlaces: number;
  dictType: string | null;
  visible: boolean;
}

export type TabularCell = string | null;

/** 台账分页二维响应（与后端 TabularPageResponse 对齐）。 */
export interface TabularPageResponse {
  columns: TabularColumnMeta[];
  rows: TabularCell[][];
  page: number;
  size: number;
  total: number;
}

/** 台账查询/导出请求体（与后端 ReportQueryRequest 对齐）。 */
export interface ReportQueryRequest {
  portIds: string[];
  startDate: string;
  endDate: string;
  filters: ReportFilterParam[];
  page?: number;
  size?: number;
}
