import { describe, expect, it } from 'vitest';
import {
  formatAxisNumber,
  formatDate,
  formatMetricValue,
  formatMoney,
  formatNav,
  formatNumber,
  formatRatio,
  formatText,
  type MetricFormatType,
  type NumericInput,
} from '../format';

const INVALID_INPUTS: NumericInput[] = [
  null,
  undefined,
  '',
  '   ',
  NaN,
  Infinity,
  -Infinity,
  'abc',
  '12abc',
];

describe('core/format 金融数值与空值约定', () => {
  it('formatNav 固定保留 4 位小数', () => {
    expect(formatNav(1.23456)).toBe('1.2346');
    expect(formatNav('1.2')).toBe('1.2000');
    expect(formatNav(0)).toBe('0.0000');
    expect(formatNav(-1.5)).toBe('-1.5000');
  });

  it('formatMoney 千分位保留 2 位小数', () => {
    expect(formatMoney(1234567.891)).toBe('1,234,567.89');
    expect(formatMoney('12345.5')).toBe('12,345.50');
    expect(formatMoney(-1234.5)).toBe('-1,234.50');
    expect(formatMoney(0)).toBe('0.00');
  });

  it('formatNumber 支持指定小数位', () => {
    expect(formatNumber(1234.567, 0)).toBe('1,235');
    expect(formatNumber('1234.567', 3)).toBe('1,234.567');
    expect(formatNumber(null, 2)).toBe('--');
  });

  it('formatRatio 支持比率与百分比', () => {
    expect(formatRatio(0.12345)).toBe('0.12');
    expect(formatRatio('0.12345', true)).toBe('12.35%');
    expect(formatRatio(1, true)).toBe('100.00%');
  });

  it('formatAxisNumber 大数按万/亿缩写', () => {
    expect(formatAxisNumber(2500000000)).toBe('25.00亿');
    expect(formatAxisNumber(1500000)).toBe('150.00万');
    expect(formatAxisNumber(-2500000000)).toBe('-25.00亿');
    expect(formatAxisNumber(1.2345, 2)).toBe('1.23');
    expect(formatAxisNumber(null)).toBe('--');
  });

  it('formatText 与 formatDate 规范化展示', () => {
    expect(formatText(' 沪深300 ')).toBe('沪深300');
    expect(formatText(null)).toBe('--');
    expect(formatText('')).toBe('--');
    expect(formatDate('2026-01-05T00:00:00Z')).toBe('2026-01-05');
    expect(formatDate('2026-02-30')).toBe('--');
    expect(formatDate(undefined)).toBe('--');
  });

  it('所有异常与空值统一返回 "--"', () => {
    for (const input of INVALID_INPUTS) {
      expect(formatNav(input)).toBe('--');
      expect(formatMoney(input)).toBe('--');
      expect(formatNumber(input)).toBe('--');
      expect(formatRatio(input)).toBe('--');
      expect(formatRatio(input, true)).toBe('--');
    }
  });

  it('formatMetricValue 支持 PERCENT 与 PERCENT_VALUE 双口径', () => {
    const cases: Array<[NumericInput, MetricFormatType, number, string]> = [
      [0.0325, 'PERCENT', 2, '3.25%'],
      ['0.0325', 'PERCENT', 4, '3.2500%'],
      [3.25, 'PERCENT_VALUE', 2, '3.25%'],
      ['3.25', 'PERCENT_VALUE', 3, '3.250%'],
      [-0.05, 'PERCENT', 2, '-5.00%'],
    ];
    for (const [value, formatType, digits, expected] of cases) {
      expect(formatMetricValue(value, null, formatType, digits)).toBe(expected);
    }
  });

  it('PERCENT 与 PERCENT_VALUE 空值及非法输入统一返回 "--"', () => {
    for (const input of INVALID_INPUTS) {
      expect(formatMetricValue(input, null, 'PERCENT', 2)).toBe('--');
      expect(formatMetricValue(input, null, 'PERCENT_VALUE', 2)).toBe('--');
    }
    expect(formatMetricValue(0.0325, null, 'PERCENT', -1)).toBe('--');
  });
});
