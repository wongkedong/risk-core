import { describe, expect, it } from 'vitest';
import type { MetricDefDto } from '@/core/metricGrouping';
import { buildTradeRecordsCsv } from '../csvExport';
import type { TradeMetricRow } from '../types';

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
  def('tran_side', '交易方向', 'TEXT'),
  def('long_amount', '交易金额', 'AMOUNT'),
  def('sec_type', '金融产品大类', 'TEXT'),
  def('rate', '票面利率', 'PERCENT', 2),
];

function makeRow(overrides: Partial<TradeMetricRow> = {}): TradeMetricRow {
  return {
    tradeId: 'T001',
    portId: 'P001',
    portName: '稳健一号',
    tranDate: '2026-01-15',
    secId: '000001',
    secName: '测试证券',
    items: [
      { metricCode: 'tran_side', numericValue: null, textValue: 'T0' },
      { metricCode: 'long_amount', numericValue: '98765.432', textValue: null },
      { metricCode: 'sec_type', numericValue: null, textValue: '债券' },
      { metricCode: 'rate', numericValue: 0.035, textValue: null },
    ],
    ...overrides,
  };
}

describe('features/trade/csvExport', () => {
  it('按模板选中列顺序生成带 UTF-8 BOM 的 CSV 表头与数据（交易日期口径）', () => {
    const csv = buildTradeRecordsCsv([makeRow()], CATALOG, ['tran_side', 'long_amount', 'rate']);
    const lines = csv.split('\r\n');

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(lines).toHaveLength(2);
    expect(lines[0]).toBe(
      '\uFEFF产品名称,交易日期,证券名称,证券代码,交易方向,交易金额,票面利率',
    );
    expect(lines[1]).toBe(
      '稳健一号,2026-01-15,测试证券,000001,T0,"98,765.43",3.50%',
    );
  });

  it('按 RFC 4180 转义逗号、双引号与换行，空值输出为空单元格', () => {
    const csv = buildTradeRecordsCsv(
      [makeRow({ secName: '沪深,300"A"', secId: null, tranDate: null, items: [] })],
      CATALOG,
      ['long_amount'],
    );
    const lines = csv.split('\r\n');

    expect(lines[1]).toBe('稳健一号,--,"沪深,300""A""",,--');
    const withNewline = buildTradeRecordsCsv(
      [makeRow({ secName: '第一行\n第二行' })],
      CATALOG,
      [],
    );
    expect(withNewline).toContain('"第一行\n第二行"');
  });

  it('空数组仅保留列头，且只导出模板中可解析的列', () => {
    const csv = buildTradeRecordsCsv([], CATALOG, ['long_amount', 'missing_code']);

    expect(csv).toBe('\uFEFF产品名称,交易日期,证券名称,证券代码,交易金额');
  });
});
