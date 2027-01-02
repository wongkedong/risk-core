import type { EChartsOption } from 'echarts';
import { formatAxisNumber, formatMoney, type NumericInput } from '@/core/format';
import type { TradeDailyPointDto, TradeDistSliceDto } from './types';

/** 分布图图形形态：横向条形 / 饼图。 */
export type TradeDistChartType = 'bar' | 'pie';

const CHART_COLORS = [
  '#2563EB', '#0EA5E9', '#10B981', '#F59E0B', '#8B5CF6',
  '#EC4899', '#14B8A6', '#F97316', '#64748B', '#94A3B8', '#CBD5E1',
];

interface TooltipParameters {
  name?: unknown;
  value?: unknown;
  percent?: unknown;
}

function toChartNumber(value: NumericInput): number {
  const num = typeof value === 'number' ? value : value === null || value === undefined ? NaN : Number(value);
  return Number.isFinite(num) ? num : 0;
}

function asText(value: unknown): string {
  return typeof value === 'string' ? value : '--';
}

function asNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/** 按日成交金额柱状 + 笔数折线双轴组合图（TRAN_DATE 升序，空日期安全剔除）。 */
export function buildDailyTradeOption(points: TradeDailyPointDto[]): EChartsOption {
  const valid = (points ?? []).filter((point) => point !== null && !!point.tranDate);
  const dates = valid.map((point) => point.tranDate ?? '');
  const amounts = valid.map((point) => toChartNumber(point.totalAmount));
  const counts = valid.map((point) => point.tradeCount);
  return {
    animation: false,
    color: ['#2563EB', '#F59E0B'],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'cross' },
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    legend: {
      top: 4,
      left: 'center',
      itemGap: 16,
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    grid: { top: 36, left: 60, right: 52, bottom: 28 },
    xAxis: {
      type: 'category',
      data: dates,
      axisLabel: { color: '#475569', fontSize: 11 },
      axisLine: { lineStyle: { color: '#E2E8F0' } },
    },
    yAxis: [
      {
        type: 'value',
        name: '成交金额',
        nameLocation: 'end',
        nameGap: 12,
        nameTextStyle: { color: '#64748B', fontSize: 11, align: 'right' },
        axisLabel: {
          color: '#475569',
          fontSize: 11,
          formatter: (value: number): string => formatAxisNumber(value),
        },
        splitLine: { lineStyle: { color: '#F1F5F9' } },
      },
      {
        type: 'value',
        name: '笔数',
        nameLocation: 'end',
        nameGap: 12,
        nameTextStyle: { color: '#64748B', fontSize: 11, align: 'left' },
        minInterval: 1,
        axisLabel: { color: '#475569', fontSize: 11 },
        splitLine: { show: false },
      },
    ],
    series: [
      {
        name: '成交金额',
        type: 'bar',
        data: amounts,
        barMaxWidth: 22,
        itemStyle: { borderRadius: [2, 2, 0, 0] },
      },
      {
        name: '成交笔数',
        type: 'line',
        yAxisIndex: 1,
        data: counts,
        smooth: true,
        symbolSize: 5,
      },
    ],
  };
}

/** 5 维分布横向条形图（成交金额降序，悬浮展示金额与占比；labelFor 仅作用于展示名）。 */
export function buildTradeDistOption(
  slices: TradeDistSliceDto[],
  chartType: TradeDistChartType = 'bar',
  labelFor?: (category: string) => string,
): EChartsOption {
  const data = (slices ?? []).map((slice) => ({
    name: labelFor ? labelFor(slice.category) : slice.category,
    value: toChartNumber(slice.totalAmount),
  }));
  return chartType === 'pie'
    ? buildDistPieOption(data)
    : buildDistBarOption(data);
}

function buildDistBarOption(data: { name: string; value: number }[]): EChartsOption {
  return {
    animation: false,
    color: ['#2563EB'],
    tooltip: {
      trigger: 'item',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      formatter: buildDistTooltipFormatter(),
    },
    grid: { top: 8, left: 110, right: 40, bottom: 44 },
    xAxis: {
      type: 'value',
      axisLabel: {
        color: '#475569',
        fontSize: 11,
        rotate: 30,
        hideOverlap: true,
        formatter: (value: number): string => formatAxisNumber(value),
      },
      splitLine: { lineStyle: { color: '#F1F5F9' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: data.map((item) => item.name),
      axisLabel: { color: '#475569', fontSize: 11 },
      axisLine: { lineStyle: { color: '#E2E8F0' } },
    },
    series: [
      {
        name: '成交金额',
        type: 'bar',
        data: data.map((item) => item.value),
        barMaxWidth: 16,
        itemStyle: { borderRadius: [0, 2, 2, 0] },
      },
    ],
  };
}

function buildDistPieOption(data: { name: string; value: number }[]): EChartsOption {
  return {
    animation: false,
    color: CHART_COLORS,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      formatter: buildDistTooltipFormatter(),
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
        name: '成交金额',
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['38%', '52%'],
        avoidLabelOverlap: true,
        label: { show: true, formatter: '{b}\n{d}%', color: '#1E293B', fontSize: 12 },
        data,
      },
    ],
  };
}

function buildDistTooltipFormatter(): (params: unknown) => string {
  return (params: unknown): string => {
    const detail: TooltipParameters = typeof params === 'object' && params !== null
      ? params as TooltipParameters
      : {};
    const name = escapeHtml(asText(detail.name));
    const amount = formatMoney(asNumber(detail.value));
    const percent = asNumber(detail.percent);
    const percentLine = percent === null ? '' : `<br/>占比：${percent}%`;
    return `${name}<br/>成交金额：${amount}${percentLine}`;
  };
}
