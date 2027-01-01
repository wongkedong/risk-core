import { describe, expect, it } from 'vitest';
import { formatMetricValue, type MetricFormatType } from '../format';
import {
  filterMetricCategoryGroups,
  groupMetricsByCategory,
  groupTrendsByFormatType,
  groupTrendsByMetric,
  isTrendSelectionAllowed,
  MAX_TREND_METRICS,
  type MetricDefDto,
} from '../metricGrouping';

const BASE_CODES = [
  'port_id', 'port_name', 'port_type', 'ccy', 'managers', 'deal_dept', 'vdate', 'mdate', 'port_stat',
];
const VAL_CODES = [
  'nav', 'lj_nav', 'net_asset', 'total_asset', 'total_liability', 'shares', 'lever_ratio',
];

function def(
  code: string,
  categoryCode: string,
  categoryName: string,
  formatType: MetricFormatType,
  trendCapable: boolean,
  decimalPlaces = 2,
  unit = '',
): MetricDefDto {
  return {
    metricCode: code,
    metricName: code,
    categoryCode,
    categoryName,
    sourceGroup: categoryCode,
    formatType,
    decimalPlaces,
    unit,
    trendCapable,
    description: '',
    sortOrder: 0,
  };
}

const CATALOG: MetricDefDto[] = [
  ...BASE_CODES.map((code, index) => def(
    code, 'BASE_INFO', '产品基本信息', index >= 6 && index <= 7 ? 'DATE' : 'TEXT', false,
  )),
  def('nav', 'VAL_SUMMARY', '估值与规模', 'NAV', true, 4),
  def('lj_nav', 'VAL_SUMMARY', '估值与规模', 'NAV', true, 4),
  def('net_asset', 'VAL_SUMMARY', '估值与规模', 'AMOUNT', true, 2, '元'),
  def('total_asset', 'VAL_SUMMARY', '估值与规模', 'AMOUNT', true, 2, '元'),
  def('total_liability', 'VAL_SUMMARY', '估值与规模', 'AMOUNT', true, 2, '元'),
  def('shares', 'VAL_SUMMARY', '估值与规模', 'NUMBER', true, 2),
  def('lever_ratio', 'VAL_SUMMARY', '估值与规模', 'RATIO', true, 2),
];

describe('core/metricGrouping 分组过滤与零空卡片', () => {
  it('T2C-3-1 仅 BASE_INFO 字段时只返回一个分组', () => {
    const groups = groupMetricsByCategory(CATALOG, BASE_CODES);
    expect(groups).toHaveLength(1);
    expect(groups[0].categoryCode).toBe('BASE_INFO');
    expect(groups[0].metrics.map((m) => m.metricCode)).toEqual(BASE_CODES);
    expect(groups.some((g) => g.categoryCode === 'VAL_SUMMARY')).toBe(false);
  });

  it('按 selectedCodes 顺序输出并忽略未配置编码', () => {
    const groups = groupMetricsByCategory(CATALOG, ['nav', 'unknown', 'port_name', 'lj_nav']);
    expect(groups.map((g) => g.categoryCode)).toEqual(['VAL_SUMMARY', 'BASE_INFO']);
    expect(groups[0].metrics.map((m) => m.metricCode)).toEqual(['nav', 'lj_nav']);
  });

  it('T2C-3-2 按 formatType 隔离走势分组，空组不出现', () => {
    const groups = groupTrendsByFormatType(CATALOG, ['nav', 'lj_nav', 'net_asset']);
    expect(groups).toHaveLength(2);
    expect(groups[0].formatType).toBe('NAV');
    expect(groups[0].title).toBe('净值走势');
    expect(groups[0].metrics.map((m) => m.metricCode)).toEqual(['nav', 'lj_nav']);
    expect(groups[1].formatType).toBe('AMOUNT');
    expect(groups[1].title).toBe('规模走势');
    expect(groups[1].metrics.map((m) => m.metricCode)).toEqual(['net_asset']);
  });

  it('T2C-3-3 空趋势列表返回空数组', () => {
    expect(groupTrendsByFormatType(CATALOG, [])).toEqual([]);
    expect(groupMetricsByCategory(CATALOG, [])).toEqual([]);
  });
});

describe('T3A-3-2 多产品按单指标趋势分组', () => {
  it('每个选中趋势指标生成 1 组且不产生未选中空组', () => {
    const groups = groupTrendsByMetric(CATALOG, ['nav', 'net_asset']);
    expect(groups).toHaveLength(2);
    expect(groups.map((g) => g.metricCode)).toEqual(['nav', 'net_asset']);
    expect(groups[0].title).toBe('nav');
    expect(groups[0].metrics).toHaveLength(1);
    expect(groups[0].metrics[0].metricCode).toBe('nav');
    expect(groups.some((g) => g.metricCode === 'shares')).toBe(false);
  });

  it('忽略未配置编码与重复编码，且空列表返回空数组', () => {
    const groups = groupTrendsByMetric(CATALOG, ['net_asset', 'unknown', 'net_asset', 'nav']);
    expect(groups.map((g) => g.metricCode)).toEqual(['net_asset', 'nav']);
    expect(groupTrendsByMetric(CATALOG, [])).toEqual([]);
  });
});

describe('6 个走势指标上限校验', () => {
  const selected = VAL_CODES;

  it('已达 6 个上限时禁止新增第 7 个，已选指标仍可保持', () => {
    expect(MAX_TREND_METRICS).toBe(6);
    const six = VAL_CODES.slice(0, 6);
    expect(isTrendSelectionAllowed(CATALOG[10], selected, six)).toBe(true);
    expect(isTrendSelectionAllowed(CATALOG[15], selected, six)).toBe(false);
    expect(isTrendSelectionAllowed(CATALOG[15], selected, VAL_CODES.slice(0, 5))).toBe(true);
  });

  it('非 trendCapable 或未勾选展示的指标禁止加入走势', () => {
    expect(isTrendSelectionAllowed(CATALOG[0], selected, [])).toBe(false);
    expect(isTrendSelectionAllowed(CATALOG[10], ['nav'], [])).toBe(false);
  });
});

describe('core/format 通用分发 formatMetricValue', () => {
  it('按 formatType 分发并保留精度与单位', () => {
    expect(formatMetricValue('1.23456', null, 'NAV', 4)).toBe('1.2346');
    expect(formatMetricValue('1234567.891', null, 'AMOUNT', 2, '元')).toBe('1,234,567.89 元');
    expect(formatMetricValue('1234.5', null, 'NUMBER', 2)).toBe('1,234.50');
    expect(formatMetricValue('0.12345', null, 'RATIO', 2)).toBe('0.12');
    expect(formatMetricValue('0.12345', null, 'PERCENT', 2)).toBe('12.35%');
    expect(formatMetricValue(null, ' 稳健一号 ', 'TEXT', 2)).toBe('稳健一号');
    expect(formatMetricValue(null, '2026-01-05T00:00:00Z', 'DATE', 2)).toBe('2026-01-05');
  });

  it('空值与非法输入统一返回 "--"', () => {
    expect(formatMetricValue(null, null, 'NAV', 4)).toBe('--');
    expect(formatMetricValue('abc', '', 'AMOUNT', 2, '元')).toBe('--');
    expect(formatMetricValue(null, '', 'TEXT', 2)).toBe('--');
  });
});

describe('Phase 3B 双口径百分比与检索过滤', () => {
  const percentCatalog: MetricDefDto[] = [
    def('port_return_1d', 'PERF_DAILY', '收益与业绩', 'PERCENT', true, 4),
    def('max_drawdown_1y', 'RISK_DAILY', '风险与久期', 'PERCENT', true, 4),
    def('allt_cash_ratio', 'ALLOC_ALLT', '大类资产配置(穿透)', 'PERCENT_VALUE', true, 4),
  ];

  it('PERCENT 与 PERCENT_VALUE 归入同一百分比走势分组', () => {
    const groups = groupTrendsByFormatType(percentCatalog, ['port_return_1d', 'allt_cash_ratio']);
    expect(groups).toHaveLength(1);
    expect(groups[0].formatType).toBe('PERCENT');
    expect(groups[0].title).toBe('百分比走势');
    expect(groups[0].metrics.map((item) => item.metricCode))
      .toEqual(['port_return_1d', 'allt_cash_ratio']);
  });

  it('filterMetricCategoryGroups 按名称或编码搜索并保留分类顺序', () => {
    const catalogWithNames: MetricDefDto[] = [
      { ...percentCatalog[0], metricName: '当日收益率' },
      { ...percentCatalog[1], metricName: '今年以来最大回撤' },
      { ...percentCatalog[2], metricName: '现金及活期占比' },
    ];
    const byName = filterMetricCategoryGroups(catalogWithNames, '回撤');
    expect(byName).toHaveLength(1);
    expect(byName[0].metrics.map((item) => item.metricCode)).toEqual(['max_drawdown_1y']);
    const byCode = filterMetricCategoryGroups(catalogWithNames, 'ALLT_');
    expect(byCode).toHaveLength(1);
    expect(byCode[0].metrics.map((item) => item.metricCode)).toEqual(['allt_cash_ratio']);
    expect(filterMetricCategoryGroups(catalogWithNames, '  ')).toHaveLength(3);
    expect(filterMetricCategoryGroups(catalogWithNames, '不存在')).toEqual([]);
  });
});
