import type { EChartsOption } from 'echarts';
import { formatMetricValue, type NumericInput } from '@/core/format';
import type { HoldingSeriesDto } from './types';

/** 时序图指标口径：全价市值 / 市值占比。 */
export type HoldingSeriesValueMode = 'mv' | 'ratio';

/** 时序图图形形态：堆叠面积 / 折线图。 */
export type HoldingSeriesChartType = 'area' | 'line';

const CHART_COLORS = [
  '#2563EB', '#0EA5E9', '#10B981', '#F59E0B', '#8B5CF6', '#EC4899',
  '#14B8A6', '#F97316', '#64748B', '#6366F1', '#84CC16',
];

interface TooltipRow {
  axisValue?: unknown;
  seriesName?: unknown;
  marker?: unknown;
  value?: unknown;
}

function toChartNumber(value: NumericInput): number | null {
  if (value === null || value === undefined) {
    return null;
  }
  const num = typeof value === 'number' ? value : Number(value.trim());
  return Number.isFinite(num) ? num : null;
}

function normalizeTooltipValue(value: unknown): NumericInput {
  if (typeof value === 'number' || typeof value === 'string') {
    return value;
  }
  if (Array.isArray(value) && value.length > 1) {
    const tail = value[1];
    if (typeof tail === 'number' || typeof tail === 'string') {
      return tail;
    }
  }
  return null;
}

function formatSeriesValue(value: NumericInput, valueMode: HoldingSeriesValueMode): string {
  return formatMetricValue(value, null, valueMode === 'ratio' ? 'PERCENT' : 'AMOUNT', 2);
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function buildTooltipFormatter(
  valueMode: HoldingSeriesValueMode,
): (params: unknown) => string {
  return (params: unknown): string => {
    if (!Array.isArray(params) || params.length === 0) {
      return '';
    }
    const rows = params as TooltipRow[];
    const rawTitle = rows[0]?.axisValue;
    const title = typeof rawTitle === 'string' || typeof rawTitle === 'number'
      ? String(rawTitle) : '--';
    const lines = rows.map((row) => {
      const name = typeof row.seriesName === 'string' ? row.seriesName : '--';
      const marker = typeof row.marker === 'string' ? row.marker : '';
      const value = normalizeTooltipValue(row.value);
      return '<div style="display:flex;align-items:center;justify-content:space-between;gap:16px;">'
        + `<span>${marker}${escapeHtml(name)}</span>`
        + `<span class="tabular-nums">${formatSeriesValue(value, valueMode)}</span></div>`;
    });
    return '<div style="min-width:220px;">'
      + `<div style="margin-bottom:4px;font-weight:600;">${escapeHtml(title)}</div>`
      + `<div style="display:flex;flex-direction:column;gap:2px;">${lines.join('')}</div>`
      + '</div>';
  };
}

/** 生成持仓时序 ECharts 配置：支持堆叠面积/折线形态与市值/占比双口径（labelFor 仅作用于展示名）。 */
export function buildHoldingSeriesOption(
  data: HoldingSeriesDto | null | undefined,
  valueMode: HoldingSeriesValueMode,
  chartType: HoldingSeriesChartType,
  labelFor?: (category: string) => string,
): EChartsOption {
  const dates = data?.dates ?? [];
  const items = data?.series ?? [];
  const isArea = chartType === 'area';
  const series = items.map((item) => {
    const rawValues = valueMode === 'ratio' ? item.ratioValues : item.mvValues;
    const values = dates.map((_, index) => toChartNumber(rawValues?.[index] ?? null));
    return {
      name: labelFor ? labelFor(item.category) : item.category,
      type: 'line' as const,
      data: values,
      symbol: isArea ? 'none' : 'circle',
      symbolSize: isArea ? undefined : 4,
      smooth: false,
      showSymbol: !isArea,
      lineStyle: { width: isArea ? 1.5 : 2 },
      emphasis: { focus: 'series' as const },
      ...(isArea ? { stack: 'total', areaStyle: { opacity: 0.35 } } : {}),
    };
  });

  return {
    animation: false,
    color: CHART_COLORS,
    grid: { left: 16, right: 24, top: 48, bottom: 24, containLabel: true },
    legend: {
      type: 'scroll',
      data: items.map((item) => (labelFor ? labelFor(item.category) : item.category)),
      top: 4,
      left: 8,
      right: 8,
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    tooltip: {
      trigger: 'axis',
      confine: true,
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      borderWidth: 1,
      padding: [8, 12],
      textStyle: { color: '#1E293B', fontSize: 12 },
      axisPointer: { type: 'line', lineStyle: { color: '#CBD5E1' } },
      formatter: buildTooltipFormatter(valueMode),
    },
    xAxis: {
      type: 'category',
      data: dates,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#E2E8F0' } },
      axisTick: { show: false },
      axisLabel: { color: '#64748B', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#E2E8F0' } },
      axisLabel: {
        color: '#64748B',
        fontSize: 11,
        formatter: (value: number) => formatSeriesValue(value, valueMode),
      },
    },
    series,
  };
}
