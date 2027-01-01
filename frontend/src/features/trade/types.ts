import type { NumericInput } from '@/core/format';
import type { MetricValueItem } from '@/core/metricGrouping';

export type { MetricValueItem };

/** 交易统计分布维度（与后端 TradeSummaryDimension 枚举名 1:1 对齐）。 */
export type TradeSummaryDimension =
  | 'TRAN_SIDE'
  | 'TRADE_MARKET'
  | 'COUNTER_PARTY'
  | 'SEC_TYPE'
  | 'INDUSTRY_SW';

/** 资产交易明细行（与后端 TradeMetricRow 1:1 对齐，日期列为原始 TRAN_DATE 口径）。 */
export interface TradeMetricRow {
  tradeId: string;
  portId: string;
  portName: string | null;
  tranDate: string | null;
  secId: string | null;
  secName: string | null;
  items: MetricValueItem[];
}

/** 按日成交点（与后端 TradeDailyAggDto 聚合结果对齐）。 */
export interface TradeDailyPointDto {
  tranDate: string | null;
  tradeCount: number;
  totalAmount: NumericInput;
}

/** 交易分布切片（与后端 TradeAggRowDto + 占比计算对齐）。 */
export interface TradeDistSliceDto {
  category: string;
  tradeCount: number;
  totalAmount: NumericInput;
  totalFee: NumericInput;
  amountRatio: NumericInput;
}

/** 交易统计响应（与后端 TradeSummaryDto 1:1 对齐）。 */
export interface TradeSummaryDto {
  startDate: string;
  endDate: string;
  dimension: TradeSummaryDimension;
  totalCount?: number;
  totalAmount?: NumericInput;
  totalFee?: NumericInput;
  secCount?: number;
  dailySeries?: TradeDailyPointDto[];
  distributions?: TradeDistSliceDto[];
}

/** 资产交易明细分页查询入参。 */
export interface TradeRecordsParams {
  portIds: string[];
  startDate: string;
  endDate: string;
  templateId: number | null;
  tranSides: string[];
  secKeyword: string | null;
  counterParty: string | null;
  includeCancelled: boolean;
  page: number;
  size: number;
}

/** 交易统计查询入参。 */
export interface TradeSummaryParams {
  portIds: string[];
  startDate: string;
  endDate: string;
  dimension: TradeSummaryDimension;
}
