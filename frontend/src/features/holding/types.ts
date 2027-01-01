import type { NumericInput } from '@/core/format';

/** 持仓明细条目 DTO（与 HoldingItemDto 1:1 对齐）。 */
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
