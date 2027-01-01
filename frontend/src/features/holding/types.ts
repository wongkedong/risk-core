import type { NumericInput } from '@/core/format';
import type { MetricValueItem } from '@/core/metricGrouping';

export type { MetricValueItem };

/** 持仓四态穿透口径（与后端 PenetrationMode 枚举 1:1 对齐）。 */
export type PenetrationMode = 'DIRECT' | 'SELF_ONLY' | 'OUTSOURCED_ONLY' | 'FULL';

/** 资产配置分类维度（与后端 AllocationDimension 枚举 1:1 对齐）。 */
export type AllocationDimension =
  | 'SEC_TYPE'
  | 'SEC_TYPE2'
  | 'INDUSTRY_SW'
  | 'ACCOUNT_CLASS_TYPE'
  | 'CURRENCY';

/** 图表形态：饼图 / 矩形树图。 */
export type AllocationChartType = 'pie' | 'treemap';

/** 资产配置分类汇总项。 */
export interface AllocationSliceDto {
  category: string;
  fullMv: NumericInput;
  mvRatio: NumericInput;
  holdingCount: number;
}

/** 资产配置汇总响应。 */
export interface HoldingAllocationDto {
  bizDate: string;
  penetrationMode: PenetrationMode;
  dimension: AllocationDimension;
  totalFullMv: NumericInput;
  slices: AllocationSliceDto[];
}

/** 资产配置联动持仓详情行（含占总市值比与占净资产比）。 */
export interface HoldingDetailRowDto {
  portId: string;
  portName: string | null;
  secId: string | null;
  secName: string | null;
  category: string | null;
  accountClassType: string | null;
  penetrateType: string | null;
  holdingAmount: NumericInput;
  fullMv: NumericInput;
  fullCost: NumericInput;
  gainloss: NumericInput;
  mvRatio: NumericInput;
  navRatio: NumericInput;
}

/** 卡片 b 全量资产动态模板行（产品 × 日期 × 资产）。 */
export interface FullAssetMetricRow {
  portId: string;
  portName: string | null;
  bizDate: string | null;
  secId: string | null;
  secName: string | null;
  items: MetricValueItem[];
}

/** 资产配置汇总查询入参。 */
export interface HoldingAllocationQuery {
  portIds: string[];
  bizDate: string;
  penetrationMode: PenetrationMode;
  dimension: AllocationDimension;
}

/** 资产配置联动明细查询入参。 */
export interface HoldingAllocationDetailsQuery extends HoldingAllocationQuery {
  category?: string | null;
  page: number;
  size: number;
}

/** 卡片 b 全量资产查询入参。 */
export interface FullAssetsQuery {
  portIds: string[];
  startDate: string;
  endDate: string;
  penetrationMode: PenetrationMode;
  templateId: number | null;
  page: number;
  size: number;
}

/** 持仓明细条目 DTO（历史单组合类型，保留供 CSV 工具兼容）。 */
export interface HoldingItemDto {
  portId: string;
  validDate: string | null;
  secId: string | null;
  secName: string | null;
  penetrateType: string | null;
  accountClassType: string | null;
  holdingAmount: NumericInput;
  fullPrice: NumericInput;
  fullMv: NumericInput;
  netCost: NumericInput;
  totalGl: NumericInput;
  urGl: NumericInput;
  rGl: NumericInput;
  /** Jackson 对 Java getRGl() 的实际序列化键名，兼容后端响应。 */
  rgl?: NumericInput;
  ccy: string | null;
}
