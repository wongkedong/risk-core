import { http } from '@/core/http';
import type { NavPointDto, OverviewSummaryDto } from './types';

export function fetchOverviewSummary(
  portId: string,
  bizDate: string,
): Promise<OverviewSummaryDto | null> {
  return http.get<OverviewSummaryDto | null>('/analytics/overview/summary', {
    params: { portId, bizDate },
  });
}

export function fetchNavSeries(
  portId: string,
  startDate: string,
  endDate: string,
): Promise<NavPointDto[]> {
  return http.get<NavPointDto[]>('/analytics/overview/nav-series', {
    params: { portId, startDate, endDate },
  });
}
