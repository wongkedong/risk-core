import { describe, expect, it } from 'vitest';
import type { EChartsOption } from 'echarts';
import { buildPieOption, buildTreemapOption } from '../allocationChartOption';
import type { AllocationSliceDto } from '../types';

interface ChartSeriesLike {
  type?: string;
  data?: Array<{
    name?: string;
    value?: number;
    itemStyle?: { opacity?: number; borderColor?: string };
  }>;
}

function firstSeries(option: EChartsOption): ChartSeriesLike {
  const series = option.series;
  const single = Array.isArray(series) ? series[0] : series;
  return single as unknown as ChartSeriesLike;
}

const SLICES: AllocationSliceDto[] = [
  { category: '债券', fullMv: '800', mvRatio: '0.8', holdingCount: 3 },
  { category: '权益', fullMv: 200, mvRatio: 0.2, holdingCount: 2 },
];

describe('features/holding/allocationChartOption', () => {
  it('buildPieOption 生成饼图数据并兼容字符串金额', () => {
    const option = buildPieOption(SLICES);
    const series = firstSeries(option);

    expect(series.type).toBe('pie');
    expect(series.data?.map((item) => item.name)).toEqual(['债券', '权益']);
    expect(series.data?.map((item) => item.value)).toEqual([800, 200]);
  });

  it('buildPieOption 选中分类时弱化其他分类', () => {
    const option = buildPieOption(SLICES, '债券');
    const series = firstSeries(option);

    expect(series.data?.[0].itemStyle?.borderColor).toBe('#1D4ED8');
    expect(series.data?.[1].itemStyle?.opacity).toBe(0.35);
  });

  it('buildTreemapOption 生成矩形树图并支持空数据', () => {
    const option = buildTreemapOption(SLICES, '权益');
    const series = firstSeries(option);

    expect(series.type).toBe('treemap');
    expect(series.data?.map((item) => item.value)).toEqual([800, 200]);
    expect(series.data?.[0].itemStyle?.opacity).toBe(0.35);
    expect(firstSeries(buildTreemapOption([])).data).toEqual([]);
  });

  it('labelFor 仅翻译展示名，不改写数据值（点击联动仍回查原始码值）', () => {
    const labelFor = (category: string): string => (category === '债券' ? 'FVTPL' : category);
    const option = buildPieOption(SLICES, '债券', labelFor);
    const series = firstSeries(option);

    expect(series.data?.map((item) => item.name)).toEqual(['FVTPL', '权益']);
    expect(series.data?.map((item) => item.value)).toEqual([800, 200]);
    expect(series.data?.[0].itemStyle?.borderColor).toBe('#1D4ED8');
  });
});
