import type { MetricTrendSeries, MetricValueItem } from '@/core/metricGrouping';

export type { MetricTrendSeries, MetricValueItem };

/** 模板驱动产品总览快照响应（与 OverviewSnapshotDto 1:1 对齐）。 */
export interface OverviewSnapshotDto {
  portId: string;
  bizDate: string;
  templateId: number | null;
  items: MetricValueItem[];
}

/** 多指标区间走势响应（与 OverviewTrendDto 1:1 对齐）。 */
export interface OverviewTrendDto {
  portId: string;
  startDate: string;
  endDate: string;
  templateId: number | null;
  dates: string[];
  series: MetricTrendSeries[];
}
