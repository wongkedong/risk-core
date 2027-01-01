import { http } from '@/core/http';
import type { HoldingItemDto } from './types';

export function fetchPenetrateTypes(portId: string, bizDate: string): Promise<string[]> {
  return http.get<string[]>('/analytics/holdings/penetrate-types', {
    params: { portId, bizDate },
  });
}

export function fetchHoldings(
  portId: string,
  bizDate: string,
  penetrateType?: string,
): Promise<HoldingItemDto[]> {
  const params: Record<string, string> = { portId, bizDate };
  if (penetrateType) {
    params.penetrateType = penetrateType;
  }
  return http.get<HoldingItemDto[]>('/analytics/holdings', { params });
}
