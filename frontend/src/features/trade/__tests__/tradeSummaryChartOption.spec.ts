import { describe, expect, it } from 'vitest';
import type { EChartsOption } from 'echarts';
import { buildDailyTradeOption, buildTradeDistOption } from '../tradeSummaryChartOption';
import type { TradeDailyPointDto, TradeDistSliceDto } from '../types';

interface SeriesLike {
  name?: string;
  type?: string;
  yAxisIndex?: number;
  data?: unknown[];
}

interface AxisLike {
  type?: string;
  data?: string[];
  minInterval?: number;
}

function seriesList(option: EChartsOption): SeriesLike[] {
  return (Array.isArray(option.series) ? option.series : [option.series]) as SeriesLike[];
}

function axisAt(option: EChartsOption, index: number): AxisLike {
  const yAxis = option.yAxis;
  const list = Array.isArray(yAxis) ? yAxis : [yAxis];
  return list[index] as unknown as AxisLike;
}

const DAILY: TradeDailyPointDto[] = [
  { tranDate: '2026-01-03', tradeCount: 8, totalAmount: '1200.50' },
  { tranDate: '2026-01-01', tradeCount: 3, totalAmount: 300 },
  { tranDate: null, tradeCount: 9, totalAmount: '999' },
];

const SLICES: TradeDistSliceDto[] = [
  { category: 'T0', tradeCount: 8, totalAmount: '1000', totalFee: '20', amountRatio: '0.8' },
  { category: '未分类', tradeCount: 2, totalAmount: 250, totalFee: '5', amountRatio: '0.2' },
];

describe('features/trade/tradeSummaryChartOption', () => {
  it('buildDailyTradeOption 生成柱线双轴组合图并剔除空日期', () => {
    const option = buildDailyTradeOption(DAILY);

    const xAxis = option.xAxis as unknown as AxisLike;
    expect(xAxis.type).toBe('category');
    expect(xAxis.data).toEqual(['2026-01-03', '2026-01-01']);

    expect(option.yAxis).toHaveLength(2);
    expect(axisAt(option, 0).type).toBe('value');
    expect(axisAt(option, 1).type).toBe('value');
    expect(axisAt(option, 1).minInterval).toBe(1);

    const series = seriesList(option);
    expect(series).toHaveLength(2);
    expect(series[0].type).toBe('bar');
    expect(series[0].data).toEqual([1200.5, 300]);
    expect(series[1].type).toBe('line');
    expect(series[1].yAxisIndex).toBe(1);
    expect(series[1].data).toEqual([8, 3]);
  });

  it('buildDailyTradeOption 空输入返回空数据骨架', () => {
    const option = buildDailyTradeOption([]);

    const xAxis = option.xAxis as unknown as AxisLike;
    expect(xAxis.data).toEqual([]);
    expect(seriesList(option)[0].data).toEqual([]);
  });

  it('buildTradeDistOption 条形图为横向 value/category 轴且金额数值化', () => {
    const option = buildTradeDistOption(SLICES, 'bar');

    expect((option.xAxis as unknown as AxisLike).type).toBe('value');
    const yAxis = option.yAxis as unknown as AxisLike;
    expect(yAxis.type).toBe('category');
    expect(yAxis.data).toEqual(['T0', '未分类']);

    const series = seriesList(option);
    expect(series[0].type).toBe('bar');
    expect(series[0].data).toEqual([1000, 250]);
  });

  it('buildTradeDistOption 饼图数据与名称对齐', () => {
    const option = buildTradeDistOption(SLICES, 'pie');

    const series = seriesList(option);
    expect(series[0].type).toBe('pie');
    const data = (series[0].data ?? []) as Array<{ name?: string; value?: number }>;
    expect(data.map((item) => item.name)).toEqual(['T0', '未分类']);
    expect(data.map((item) => item.value)).toEqual([1000, 250]);
  });

  it('buildTradeDistOption 空输入返回空数据', () => {
    expect((seriesList(buildTradeDistOption([], 'bar'))[0].data ?? [])).toEqual([]);
    expect((seriesList(buildTradeDistOption([], 'pie'))[0].data ?? [])).toEqual([]);
  });

  it('buildTradeDistOption labelFor 仅翻译展示名，不改动金额数据', () => {
    const option = buildTradeDistOption(SLICES, 'bar', (category) =>
      category === 'T0' ? '买入' : category);

    const yAxis = option.yAxis as unknown as AxisLike;
    expect(yAxis.data).toEqual(['买入', '未分类']);
    expect(seriesList(option)[0].data).toEqual([1000, 250]);
  });
});
