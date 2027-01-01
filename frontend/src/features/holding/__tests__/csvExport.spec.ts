import { describe, expect, it } from 'vitest';
import type { MetricDefDto } from '@/core/metricGrouping';
import { buildFullAssetCsv } from '../csvExport';
import type { FullAssetMetricRow } from '../types';

function def(code: string, name: string, formatType: MetricDefDto['formatType'],
  decimalPlaces = 2, unit = ''): MetricDefDto {
  return {
    metricCode: code,
    metricName: name,
    categoryCode: 'CAT',
    categoryName: '分类',
    sourceGroup: 'GROUP',
    formatType,
    decimalPlaces,
    unit,
    trendCapable: false,
    description: '',
    sortOrder: 1,
  };
}

const CATALOG: MetricDefDto[] = [
  def('full_mv', '全价市值', 'AMOUNT'),
  def('sec_type', '金融产品大类', 'TEXT'),
  def('rate', '票面利率', 'PERCENT', 2),
];

function makeRow(overrides: Partial<FullAssetMetricRow> = {}): FullAssetMetricRow {
  return {
    portId: 'P001',
    portName: '稳健一号',
    bizDate: '2026-03-31',
    secId: '000001',
    secName: '测试证券',
    items: [
      { metricCode: 'full_mv', numericValue: '12345.678', textValue: null },
      { metricCode: 'sec_type', numericValue: null, textValue: '债券' },
      { metricCode: 'rate', numericValue: 0.035, textValue: null },
    ],
    ...overrides,
  };
}

describe('features/holding/csvExport', () => {
  it('按模板选中列顺序生成带 UTF-8 BOM 的 CSV 表头与数据', () => {
    const csv = buildFullAssetCsv([makeRow()], CATALOG, ['sec_type', 'full_mv', 'rate']);
    const lines = csv.split('\r\n');

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(lines).toHaveLength(2);
    expect(lines[0]).toBe(
      '\uFEFF产品名称,统计日期,证券名称,证券代码,金融产品大类,全价市值,票面利率',
    );
    expect(lines[1]).toBe(
      '稳健一号,2026-03-31,测试证券,000001,债券,"12,345.68",3.50%',
    );
  });

  it('按 RFC 4180 转义逗号、双引号与换行，空值输出为空单元格', () => {
    const csv = buildFullAssetCsv(
      [makeRow({ secName: '沪深,300"A"', secId: null, items: [] })],
      CATALOG,
      ['full_mv'],
    );
    const lines = csv.split('\r\n');

    expect(lines[1]).toBe('稳健一号,2026-03-31,"沪深,300""A""",,--');
    const withNewline = buildFullAssetCsv(
      [makeRow({ secName: '第一行\n第二行' })],
      CATALOG,
      [],
    );
    expect(withNewline).toContain('"第一行\n第二行"');
  });

  it('空数组仅保留列头，且只导出模板中可解析的列', () => {
    const csv = buildFullAssetCsv([], CATALOG, ['full_mv', 'missing_code']);

    expect(csv).toBe('\uFEFF产品名称,统计日期,证券名称,证券代码,全价市值');
  });
});
