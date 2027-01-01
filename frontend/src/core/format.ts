export type NumericInput = number | string | null | undefined;

const EMPTY = '--';

function toFiniteNumber(val: NumericInput): number | null {
  if (val === null || val === undefined) {
    return null;
  }
  if (typeof val === 'number') {
    return Number.isFinite(val) ? val : null;
  }
  const trimmed = val.trim();
  if (trimmed === '') {
    return null;
  }
  const parsed = Number(trimmed);
  return Number.isFinite(parsed) ? parsed : null;
}

function groupInteger(intPart: string): string {
  return intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

/** 千分位数字格式化，默认保留 2 位小数；空值与非法值统一 "--"。 */
export function formatNumber(val: NumericInput, digits = 2): string {
  const num = toFiniteNumber(val);
  if (num === null || !Number.isInteger(digits) || digits < 0 || digits > 20) {
    return EMPTY;
  }
  const fixed = num.toFixed(digits);
  const [intPart, fracPart] = fixed.split('.');
  return fracPart ? `${groupInteger(intPart)}.${fracPart}` : groupInteger(intPart);
}

/** 坐标轴刻度：大数按 万/亿 缩写，避免长数字挤占绘图区或被裁剪；空值 "--"。 */
export function formatAxisNumber(val: NumericInput, digits = 2): string {
  const num = toFiniteNumber(val);
  if (num === null) {
    return EMPTY;
  }
  const abs = Math.abs(num);
  if (abs >= 1e8) {
    return `${formatNumber(num / 1e8, digits)}亿`;
  }
  if (abs >= 1e4) {
    return `${formatNumber(num / 1e4, digits)}万`;
  }
  return formatNumber(num, digits);
}

/** 单位净值/累计净值固定保留 4 位小数；空值 "--"。 */
export function formatNav(val: NumericInput): string {
  const num = toFiniteNumber(val);
  return num === null ? EMPTY : num.toFixed(4);
}

/** 金额与份额默认千分位保留 2 位小数；空值 "--"。 */
export function formatMoney(val: NumericInput): string {
  return formatNumber(val, 2);
}

/** 比率保留 2 位小数，asPercent 为 true 时按百分比展示。 */
export function formatRatio(val: NumericInput, asPercent = false): string {
  const num = toFiniteNumber(val);
  if (num === null) {
    return EMPTY;
  }
  const formatted = formatNumber(asPercent ? num * 100 : num, 2);
  return asPercent ? `${formatted}%` : formatted;
}

function formatPercent(val: NumericInput, digits: number, decimalScale: boolean): string {
  const num = toFiniteNumber(val);
  if (num === null || !Number.isInteger(digits) || digits < 0 || digits > 20) {
    return EMPTY;
  }
  const value = decimalScale ? num * 100 : num;
  return `${value.toFixed(digits)}%`;
}

/** 文本空值统一 "--"。 */
export function formatText(val: string | null | undefined): string {
  if (val === null || val === undefined) {
    return EMPTY;
  }
  const trimmed = val.trim();
  return trimmed === '' ? EMPTY : trimmed;
}

/** 指标展示格式类型（与后端 meta_metric.format_type 对齐）。 */
export type MetricFormatType =
  | 'TEXT'
  | 'DATE'
  | 'NAV'
  | 'AMOUNT'
  | 'NUMBER'
  | 'RATIO'
  | 'PERCENT'
  | 'PERCENT_VALUE';

/** 按 formatType 分发格式化，空值与非法值统一返回 "--"。 */
export function formatMetricValue(
  numericVal: NumericInput,
  textVal: string | null | undefined,
  formatType: MetricFormatType | string | null | undefined,
  decimalPlaces = 2,
  unit = '',
): string {
  switch (formatType) {
    case 'TEXT':
      return formatText(textVal);
    case 'DATE':
      return formatDate(textVal);
    case 'NAV':
    case 'AMOUNT':
    case 'NUMBER':
      return appendUnit(formatNumber(numericVal, decimalPlaces), unit);
    case 'RATIO':
      return formatRatio(numericVal, false);
    case 'PERCENT':
      return formatPercent(numericVal, decimalPlaces, true);
    case 'PERCENT_VALUE':
      return formatPercent(numericVal, decimalPlaces, false);
    default: {
      const text = formatText(textVal);
      if (text !== EMPTY) {
        return text;
      }
      return appendUnit(formatNumber(numericVal, decimalPlaces), unit);
    }
  }
}

function appendUnit(formatted: string, unit: string): string {
  const trimmed = unit.trim();
  if (formatted === EMPTY || trimmed === '') {
    return formatted;
  }
  return `${formatted} ${trimmed}`;
}

/** 日期规范化为 YYYY-MM-DD，非法或空值返回 "--"。 */
export function formatDate(val: string | null | undefined): string {
  const text = formatText(val);
  if (text === EMPTY) {
    return EMPTY;
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(text);
  if (!match) {
    return text;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(Date.UTC(year, month - 1, day));
  if (
    date.getUTCFullYear() !== year
    || date.getUTCMonth() !== month - 1
    || date.getUTCDate() !== day
  ) {
    return EMPTY;
  }
  return `${match[1]}-${match[2]}-${match[3]}`;
}
