import { http } from '@/core/http';
import type { PageResult } from '@/core/types';
import type {
  TradeMetricRow,
  TradeRecordsParams,
  TradeSummaryDto,
  TradeSummaryParams,
} from './types';

/** 交易统计（卡片 a）：KPI + 按日走势 + 5 维分布。 */
export function fetchTradeSummary(
  params: TradeSummaryParams,
): Promise<TradeSummaryDto | null> {
  return http.get<TradeSummaryDto | null>('/analytics/trade/summary', {
    params: {
      portIds: params.portIds.join(','),
      startDate: params.startDate,
      endDate: params.endDate,
      dimension: params.dimension,
    },
  });
}

/** 资产交易明细分页（卡片 b，模板动态投影）。 */
export function fetchTradeRecords(
  params: TradeRecordsParams,
): Promise<PageResult<TradeMetricRow> | null> {
  return http.get<PageResult<TradeMetricRow> | null>('/analytics/trade/records', {
    params: {
      portIds: params.portIds.join(','),
      startDate: params.startDate,
      endDate: params.endDate,
      templateId: params.templateId,
      tranSides: params.tranSides.join(','),
      secKeyword: params.secKeyword,
      counterParty: params.counterParty,
      includeCancelled: params.includeCancelled,
      page: params.page,
      size: params.size,
    },
  });
}
