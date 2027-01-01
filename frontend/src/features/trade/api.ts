import { http } from '@/core/http';
import type { TradePageResult, TradeQueryParams } from './types';

export function fetchTrades(params: TradeQueryParams): Promise<TradePageResult> {
  return http.get<TradePageResult>('/analytics/trades', { params });
}
