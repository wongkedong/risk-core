import { http } from '@/core/http';
import type { PageResult } from '@/core/types';
import type {
  FullAssetMetricRow,
  FullAssetsQuery,
  HoldingAllocationDetailsQuery,
  HoldingAllocationDto,
  HoldingAllocationQuery,
  HoldingDetailRowDto,
} from './types';

function buildDetailsParams(
  params: HoldingAllocationDetailsQuery,
): Record<string, string | number> {
  const query: Record<string, string | number> = {
    portIds: params.portIds.join(','),
    bizDate: params.bizDate,
    penetrationMode: params.penetrationMode,
    dimension: params.dimension,
    page: params.page,
    size: params.size,
  };
  if (params.category) {
    query.category = params.category;
  }
  return query;
}

/** 卡片 a：多组合汇总资产配置。 */
export function fetchHoldingAllocation(
  params: HoldingAllocationQuery,
): Promise<HoldingAllocationDto | null> {
  return http.get<HoldingAllocationDto | null>('/analytics/holding/allocation', {
    params: {
      portIds: params.portIds.join(','),
      bizDate: params.bizDate,
      penetrationMode: params.penetrationMode,
      dimension: params.dimension,
    },
  });
}

/** 卡片 a：联动持仓详情分页（含占总市值比 / 占净资产比）。 */
export function fetchHoldingAllocationDetails(
  params: HoldingAllocationDetailsQuery,
): Promise<PageResult<HoldingDetailRowDto> | null> {
  return http.get<PageResult<HoldingDetailRowDto> | null>(
    '/analytics/holding/allocation/details',
    { params: buildDetailsParams(params) },
  );
}

/** 卡片 b：全量资产模板动态投影分页。 */
export function fetchFullAssets(
  params: FullAssetsQuery,
): Promise<PageResult<FullAssetMetricRow> | null> {
  const query: Record<string, string | number> = {
    portIds: params.portIds.join(','),
    startDate: params.startDate,
    endDate: params.endDate,
    penetrationMode: params.penetrationMode,
    page: params.page,
    size: params.size,
  };
  if (params.templateId !== null && params.templateId !== undefined) {
    query.templateId = params.templateId;
  }
  return http.get<PageResult<FullAssetMetricRow> | null>('/analytics/holding/full-assets', {
    params: query,
  });
}
