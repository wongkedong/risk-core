import type { NumericInput } from '@/core/format';
import type { PageResult } from '@/core/types';

/** 交易流水条目 DTO（与 TradeItemDto 1:1 对齐）。 */
export interface TradeItemDto {
  tradeId: string;
  portId: string;
  tranDate: string | null;
  secId: string | null;
  tranSide: string | null;
  longQuantity: NumericInput;
  fullPrice: NumericInput;
  longAmount: NumericInput;
  longTranFee: NumericInput;
  tranCommision: NumericInput;
  tranStatus: string | null;
  dealDep: string | null;
}

/** 交易分页查询参数。 */
export interface TradeQueryParams {
  portId: string;
  startDate: string;
  endDate: string;
  page: number;
  size: number;
}

export type TradePageResult = PageResult<TradeItemDto>;
