import type { MetricValueItem, PortfolioMetricTrendSeries } from '@/core/metricGrouping';

export type { MetricValueItem, PortfolioMetricTrendSeries };

/** 产品总览分页单行记录（与后端 OverviewMetricRow 1:1 对齐）。 */
export interface OverviewMetricRow {
  portId: string;
  portName: string | null;
  bizDate: string | null;
  items: MetricValueItem[];
}

/** 多组合多指标区间走势响应（与后端 OverviewTrendDto 1:1 对齐）。 */
export interface OverviewTrendDto {
  portIds: string[];
  startDate: string;
  endDate: string;
  templateId: number | null;
  dates: string[];
  series: PortfolioMetricTrendSeries[];
}

/** 分页记录查询入参。 */
export interface OverviewRecordsParams {
  portIds: string[];
  startDate: string;
  endDate: string;
  templateId: number | null;
  page: number;
  size: number;
}

/** 多组合走势查询入参。 */
export interface OverviewTrendsParams {
  portIds: string[];
  startDate: string;
  endDate: string;
  templateId: number | null;
}
