import type { EChartsOption } from 'echarts';
import { formatNav } from '@/core/format';
import type { NavPointDto } from './types';

function toChartNumber(value: NavPointDto['nav']): number | null {
  if (value === null || value === undefined) {
    return null;
  }
  const num = typeof value === 'number' ? value : Number(value.trim());
  return Number.isFinite(num) ? num : null;
}

/** 纯函数生成浅色机构投研风净值折线图 Option。 */
export function buildNavChartOption(points: NavPointDto[]): EChartsOption {
  const dates = points.map((point) => point.validDate ?? '');
  const navSeries = points.map((point) => toChartNumber(point.nav));
  const ljNavSeries = points.map((point) => toChartNumber(point.ljNav));

  return {
    animation: false,
    color: ['#1D4ED8', '#0F766E'],
    grid: { left: 56, right: 24, top: 48, bottom: 36 },
    legend: {
      data: ['单位净值', '累计净值'],
      top: 8,
      right: 16,
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      valueFormatter: (value: unknown) => (
        typeof value === 'number' ? formatNav(value) : '--'
      ),
    },
    xAxis: {
      type: 'category',
      data: dates,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#E2E8F0' } },
      axisLabel: { color: '#64748B', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      scale: true,
      splitLine: { lineStyle: { color: '#E2E8F0' } },
      axisLabel: {
        color: '#64748B',
        fontSize: 11,
        formatter: (value: number) => formatNav(value),
      },
    },
    series: [
      {
        name: '单位净值',
        type: 'line',
        data: navSeries,
        showSymbol: false,
        lineStyle: { width: 2 },
        connectNulls: false,
      },
      {
        name: '累计净值',
        type: 'line',
        data: ljNavSeries,
        showSymbol: false,
        lineStyle: { width: 2, type: 'dashed' },
        connectNulls: false,
      },
    ],
  };
}
