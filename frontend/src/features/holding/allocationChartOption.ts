import type { EChartsOption } from 'echarts';
import { formatMoney, formatRatio, type NumericInput } from '@/core/format';
import type { AllocationSliceDto } from './types';

const CHART_COLORS = [
  '#2563EB', '#0EA5E9', '#10B981', '#F59E0B', '#8B5CF6',
  '#EC4899', '#14B8A6', '#F97316', '#64748B',
];

interface ChartItem {
  name: string;
  value: number;
  itemStyle: {
    opacity?: number;
    borderColor?: string;
    borderWidth?: number;
  };
}

interface TooltipParameters {
  name?: string;
  value?: unknown;
}

function toNumber(value: NumericInput): number {
  if (value === null || value === undefined) {
    return 0;
  }
  const num = typeof value === 'number' ? value : Number(value.trim());
  return Number.isFinite(num) ? num : 0;
}

function totalValue(slices: AllocationSliceDto[]): number {
  return slices.reduce((sum, slice) => sum + toNumber(slice.fullMv), 0);
}

function sliceItemStyle(category: string, selectedCategory?: string | null): ChartItem['itemStyle'] {
  if (!selectedCategory) {
    return { borderColor: '#FFFFFF', borderWidth: 1 };
  }
  if (selectedCategory === category) {
    return { borderColor: '#1D4ED8', borderWidth: 2 };
  }
  return { opacity: 0.35 };
}

function buildChartData(slices: AllocationSliceDto[], selectedCategory?: string | null): ChartItem[] {
  return slices.map((slice) => ({
    name: slice.category,
    value: toNumber(slice.fullMv),
    itemStyle: sliceItemStyle(slice.category, selectedCategory),
  }));
}

function buildTooltipFormatter(total: number): (params: unknown) => string {
  return (params: unknown): string => {
    const detail: TooltipParameters = typeof params === 'object' && params !== null
      ? params as TooltipParameters
      : {};
    const name = detail.name ?? '--';
    const value = typeof detail.value === 'number' ? detail.value : null;
    const ratio = value !== null && total > 0 ? value / total : null;
    return `${name}<br/>全价市值：${formatMoney(value)}<br/>占比：${formatRatio(ratio, true)}`;
  };
}

/** 生成浅色主题饼图配置（支持点击分类高亮）。 */
export function buildPieOption(
  slices: AllocationSliceDto[],
  selectedCategory?: string | null,
): EChartsOption {
  const total = totalValue(slices);
  return {
    animation: false,
    color: CHART_COLORS,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      formatter: buildTooltipFormatter(total),
    },
    legend: {
      type: 'scroll',
      orient: 'vertical',
      right: 8,
      top: 16,
      bottom: 16,
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    series: [
      {
        name: '资产配置',
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['38%', '52%'],
        avoidLabelOverlap: true,
        label: { show: true, formatter: '{b}\n{d}%', color: '#1E293B', fontSize: 12 },
        data: buildChartData(slices, selectedCategory),
      },
    ],
  };
}

/** 生成浅色主题矩形树图配置（支持点击分类高亮）。 */
export function buildTreemapOption(
  slices: AllocationSliceDto[],
  selectedCategory?: string | null,
): EChartsOption {
  const total = totalValue(slices);
  return {
    animation: false,
    color: CHART_COLORS,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      formatter: buildTooltipFormatter(total),
    },
    series: [
      {
        name: '资产配置',
        type: 'treemap',
        top: 8,
        left: 8,
        right: 8,
        bottom: 8,
        nodeClick: false,
        breadcrumb: { show: false },
        label: { show: true, formatter: '{b}\n{d}%', color: '#1E293B', fontSize: 12 },
        itemStyle: { borderColor: '#FFFFFF', borderWidth: 1, gapWidth: 2 },
        data: buildChartData(slices, selectedCategory),
      },
    ],
  };
}
