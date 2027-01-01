import { http } from '@/core/http';
import type { OverviewSnapshotDto, OverviewTrendDto } from './types';

export function fetchOverviewSummary(
  portId: string,
  bizDate: string,
  templateId: number | null,
): Promise<OverviewSnapshotDto | null> {
  return http.get<OverviewSnapshotDto | null>('/analytics/overview/summary', {
    params: { portId, bizDate, templateId },
  });
}

export function fetchOverviewTrends(
  portId: string,
  startDate: string,
  endDate: string,
  templateId: number | null,
): Promise<OverviewTrendDto | null> {
  return http.get<OverviewTrendDto | null>('/analytics/overview/trends', {
    params: { portId, startDate, endDate, templateId },
  });
}
