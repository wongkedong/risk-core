import { describe, expect, it } from 'vitest';
import type { EChartsOption } from 'echarts';
import { buildHoldingSeriesOption } from '../holdingSeriesChartOption';
import type { HoldingSeriesDto } from '../types';

interface SeriesLike {
  name?: string;
  type?: string;
  stack?: string;
  areaStyle?: unknown;
  data?: Array<number | string | null>;
}

interface AxisLike {
  axisLabel?: { formatter?: (value: number) => string };
}

interface TooltipLike {
  trigger?: string;
  formatter?: (params: unknown) => string;
}

const DATA: HoldingSeriesDto = {
  startDate: '2026-01-01',
  endDate: '2026-01-31',
  penetrationMode: 'DIRECT',
  dimension: 'SEC_TYPE',
  dates: ['2026-01-02', '2026-01-03'],
  totalMvValues: [1000, 1200],
  series: [
    { category: '债券', mvValues: [600, 700], ratioValues: [0.6, 0.583333] },
    { category: '权益', mvValues: [400, 500], ratioValues: [0.4, 0.416667] },
  ],
};

function seriesList(option: EChartsOption): SeriesLike[] {
  const series = option.series;
  return (Array.isArray(series) ? series : series ? [series] : []) as unknown as SeriesLike[];
}

function yAxisLike(option: EChartsOption): AxisLike {
  return option.yAxis as unknown as AxisLike;
}

function tooltipLike(option: EChartsOption): TooltipLike {
  return option.tooltip as unknown as TooltipLike;
}

describe('features/holding/holdingSeriesChartOption', () => {
  it('堆叠面积图使用 stack=total 与 areaStyle，并按市值格式化 Tooltip 与 Y 轴', () => {
    const option = buildHoldingSeriesOption(DATA, 'mv', 'area');
    const series = seriesList(option);

    expect(series.map((item) => item.name)).toEqual(['债券', '权益']);
    for (const item of series) {
      expect(item.type).toBe('line');
      expect(item.stack).toBe('total');
      expect(item.areaStyle).toBeTruthy();
    }
    expect(series[0].data).toEqual([600, 700]);
    expect(series[1].data).toEqual([400, 500]);
    expect(yAxisLike(option).axisLabel?.formatter?.(1000)).toBe('1,000.00');
    expect(tooltipLike(option).trigger).toBe('axis');
    const html = tooltipLike(option).formatter?.([
      { axisValue: '2026-01-02', seriesName: '债券', value: 600, marker: '' },
    ]);
    expect(html).toContain('2026-01-02');
    expect(html).toContain('600.00');
  });

  it('折线图不叠加 stack 与 areaStyle', () => {
    const option = buildHoldingSeriesOption(DATA, 'mv', 'line');
    const series = seriesList(option);

    expect(series).toHaveLength(2);
    for (const item of series) {
      expect(item.type).toBe('line');
      expect(item.stack).toBeUndefined();
      expect(item.areaStyle).toBeUndefined();
    }
    expect(series[1].data).toEqual([400, 500]);
  });

  it('占比口径使用 ratioValues 并按 PERCENT 格式化', () => {
    const option = buildHoldingSeriesOption(DATA, 'ratio', 'area');
    const series = seriesList(option);

    expect(series[0].data).toEqual([0.6, 0.583333]);
    expect(series[1].data).toEqual([0.4, 0.416667]);
    expect(yAxisLike(option).axisLabel?.formatter?.(0.5)).toBe('50.00%');
    const html = tooltipLike(option).formatter?.([
      { axisValue: '2026-01-02', seriesName: '债券', value: 0.6, marker: '' },
      { axisValue: '2026-01-02', seriesName: '权益', value: null, marker: '' },
    ]);
    expect(html).toContain('60.00%');
    expect(html).toContain('--');
  });

  it('空数据与空值安全降级，Tooltip 对特殊字符做转义', () => {
    const empty = buildHoldingSeriesOption(null, 'mv', 'area');
    expect(seriesList(empty)).toEqual([]);
    expect(tooltipLike(empty).formatter?.([])).toBe('');
    expect(tooltipLike(empty).formatter?.(null)).toBe('');

    const sparse = buildHoldingSeriesOption({
      ...DATA,
      series: [{ category: '<b>其他</b>', mvValues: ['800', null], ratioValues: [null, 0.2] }],
    }, 'mv', 'area');
    expect(seriesList(sparse)[0].data).toEqual([800, null]);
    const html = tooltipLike(sparse).formatter?.([
      { axisValue: '2026-01-02', seriesName: '<b>其他</b>', value: '800', marker: '' },
    ]);
    expect(html).toContain('&lt;b&gt;其他&lt;/b&gt;');
    expect(html).toContain('800.00');
  });
});
