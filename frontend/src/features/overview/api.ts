import { http } from '@/core/http';
import type { PageResult } from '@/core/types';
import type {
  OverviewMetricRow,
  OverviewRecordsParams,
  OverviewTrendDto,
  OverviewTrendsParams,
} from './types';

export function fetchOverviewRecords(
  params: OverviewRecordsParams,
): Promise<PageResult<OverviewMetricRow> | null> {
  return http.get<PageResult<OverviewMetricRow> | null>('/analytics/overview/records', {
    params: {
      portIds: params.portIds.join(','),
      startDate: params.startDate,
      endDate: params.endDate,
      templateId: params.templateId,
      page: params.page,
      size: params.size,
    },
  });
}

export function fetchOverviewTrends(
  params: OverviewTrendsParams,
): Promise<OverviewTrendDto | null> {
  return http.get<OverviewTrendDto | null>('/analytics/overview/trends', {
    params: {
      portIds: params.portIds.join(','),
      startDate: params.startDate,
      endDate: params.endDate,
      templateId: params.templateId,
    },
  });
}
