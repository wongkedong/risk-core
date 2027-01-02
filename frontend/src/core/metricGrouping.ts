import type { MetricFormatType } from './format';

/** 单模板趋势指标硬上限与展示指标硬下限（与后端常量对齐）。 */
export const MAX_TREND_METRICS = 6;
export const MIN_VISIBLE_METRICS = 1;

export type MetricScope = 'SYSTEM' | 'PRIVATE';
export type RangeKey = '1M' | '3M' | '6M' | '1Y' | 'YTD';

/** 指标元数据 DTO（与 MetricDefDto 对齐，trendCapable 归一化为 boolean）。 */
export interface MetricDefDto {
  metricCode: string;
  metricName: string;
  categoryCode: string;
  categoryName: string;
  sourceGroup: string;
  formatType: MetricFormatType;
  decimalPlaces: number;
  unit: string;
  trendCapable: boolean;
  description: string;
  sortOrder: number;
  /** 码值类指标关联的字典类型（sys_dict.dict_type），渲染层据此翻译。 */
  dictType?: string | null;
}

/** 模板出参 DTO（与 MetricTemplateDto 对齐）。 */
export interface MetricTemplateDto {
  id: number;
  moduleKey: string;
  templateName: string;
  scope: MetricScope;
  ownerUserId: number | null;
  isDefault: boolean;
  metricCodes: string[];
  trendMetricCodes: string[];
}

/** 新建/更新模板入参 DTO。 */
export interface SaveMetricTemplatePayload {
  moduleKey: string;
  templateName: string;
  metricCodes: string[];
  trendMetricCodes: string[];
}

/** 跨模块共享标量值 DTO（金融数值保留字符串精度）。 */
export interface MetricValueItem {
  metricCode: string;
  numericValue: number | string | null;
  textValue: string | null;
}

/** 跨模块共享趋势序列 DTO。 */
export interface MetricTrendSeries {
  metricCode: string;
  values: (number | string | null)[];
}

/** 多组合趋势单条序列（与后端 PortfolioMetricTrendSeries 对齐）。 */
export interface PortfolioMetricTrendSeries {
  portId: string;
  portName: string | null;
  metricCode: string;
  values: (number | string | null)[];
}

/** 分组纯函数所需的最小结构。 */
export interface MetricGroupDef {
  metricCode: string;
  metricName: string;
  categoryCode: string;
  categoryName: string;
  formatType: MetricFormatType | string;
  trendCapable: boolean | number;
}

export interface MetricCategoryGroup<T extends MetricGroupDef = MetricGroupDef> {
  categoryCode: string;
  categoryName: string;
  metrics: T[];
}

export interface TrendFormatGroup<T extends MetricGroupDef = MetricGroupDef> {
  formatType: MetricFormatType | string;
  title: string;
  metrics: T[];
}

export interface MetricTrendGroup<T extends MetricGroupDef = MetricGroupDef> {
  metric: T;
  metricCode: string;
  metricName: string;
  formatType: MetricFormatType | string;
  title: string;
  metrics: T[];
}

const FORMAT_GROUP_TITLES: Record<string, string> = {
  NAV: '净值走势',
  AMOUNT: '规模走势',
  NUMBER: '份额走势',
  RATIO: '比率走势',
  PERCENT: '百分比走势',
  PERCENT_VALUE: '百分比走势',
};

/** 关键字按指标名称或编码过滤并按分类聚合（仅影响展示，不改变已勾选集合）。 */
export function filterMetricCategoryGroups<T extends MetricGroupDef>(
  metricDefs: readonly T[],
  keyword: string,
): MetricCategoryGroup<T>[] {
  const normalized = keyword.trim().toLowerCase();
  const matched = normalized === ''
    ? [...metricDefs]
    : metricDefs.filter((def) => def.metricName.toLowerCase().includes(normalized)
      || def.metricCode.toLowerCase().includes(normalized));
  return groupMetricsByCategory(matched, matched.map((item) => item.metricCode));
}

/** 按 selectedCodes 顺序聚合成非空 category 分组；未选字段的类别绝不出现。 */
export function groupMetricsByCategory<T extends MetricGroupDef>(
  metricDefs: readonly T[],
  selectedCodes: readonly string[],
): MetricCategoryGroup<T>[] {
  const defByCode = new Map<string, T>();
  for (const def of metricDefs) {
    defByCode.set(def.metricCode, def);
  }
  const groups = new Map<string, MetricCategoryGroup<T>>();
  for (const code of selectedCodes) {
    const def = defByCode.get(code);
    if (!def) {
      continue;
    }
    let group = groups.get(def.categoryCode);
    if (!group) {
      group = { categoryCode: def.categoryCode, categoryName: def.categoryName, metrics: [] };
      groups.set(def.categoryCode, group);
    }
    group.metrics.push(def);
  }
  return [...groups.values()];
}

/** 按 trendCodes 顺序聚合成按 formatType 隔离的非空白分组。 */
export function groupTrendsByFormatType<T extends MetricGroupDef>(
  metricDefs: readonly T[],
  trendCodes: readonly string[],
): TrendFormatGroup<T>[] {
  const defByCode = new Map<string, T>();
  for (const def of metricDefs) {
    defByCode.set(def.metricCode, def);
  }
  const groups = new Map<string, TrendFormatGroup<T>>();
  for (const code of trendCodes) {
    const def = defByCode.get(code);
    if (!def) {
      continue;
    }
    const normalizedFormatType = def.formatType === 'PERCENT_VALUE' ? 'PERCENT' : def.formatType;
    let group = groups.get(normalizedFormatType);
    if (!group) {
      group = {
        formatType: normalizedFormatType,
        title: FORMAT_GROUP_TITLES[normalizedFormatType] ?? normalizedFormatType,
        metrics: [],
      };
      groups.set(normalizedFormatType, group);
    }
    group.metrics.push(def);
  }
  return [...groups.values()];
}

/** 多产品模式：每个选中趋势指标严格生成 1 组（一指标一图），未选中/未配置编码不产生空组。 */
export function groupTrendsByMetric<T extends MetricGroupDef>(
  metricDefs: readonly T[],
  trendCodes: readonly string[],
): MetricTrendGroup<T>[] {
  const defByCode = new Map<string, T>();
  for (const def of metricDefs) {
    defByCode.set(def.metricCode, def);
  }
  const seen = new Set<string>();
  const groups: MetricTrendGroup<T>[] = [];
  for (const code of trendCodes) {
    if (seen.has(code)) {
      continue;
    }
    const def = defByCode.get(code);
    if (!def) {
      continue;
    }
    seen.add(code);
    groups.push({
      metric: def,
      metricCode: def.metricCode,
      metricName: def.metricName,
      formatType: def.formatType,
      title: def.metricName,
      metrics: [def],
    });
  }
  return groups;
}

/** 走势复选框可用性：已勾选展示、trendCapable，且未达 6 个上限。 */
export function isTrendSelectionAllowed(
  metric: Pick<MetricGroupDef, 'metricCode' | 'trendCapable'>,
  selectedCodes: readonly string[],
  trendCodes: readonly string[],
): boolean {
  if (!selectedCodes.includes(metric.metricCode)) {
    return false;
  }
  const capable = metric.trendCapable === true || metric.trendCapable === 1;
  if (!capable) {
    return false;
  }
  return trendCodes.includes(metric.metricCode) || trendCodes.length < MAX_TREND_METRICS;
}
