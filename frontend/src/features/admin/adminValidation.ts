import type { CkColumnInfoDto, SaveAdminMetricPayload, SaveSystemTemplatePayload } from './types';

/** 业务模块选项（与后端 MODULE_ALLOWED_GRAINS 的 key 对齐）。 */
export const MODULE_OPTIONS = [
  { key: 'overview', label: '产品总览' },
  { key: 'holding', label: '持仓分析' },
  { key: 'trade', label: '交易分析' },
] as const;

export const GRAIN_OPTIONS = ['PORTFOLIO', 'HOLDING', 'TRADE', 'ASSET'] as const;

export const FORMAT_TYPE_OPTIONS = [
  'TEXT', 'DATE', 'NAV', 'AMOUNT', 'NUMBER', 'RATIO', 'PERCENT',
] as const;

export const VALUE_TYPE_OPTIONS = ['DECIMAL', 'TEXT', 'DATE'] as const;

/** 粒度允许模块白名单（与后端 MetricGrainPolicy 对齐）。 */
export function allowedModulesForGrain(grain: string | null | undefined): string[] {
  switch (grain) {
    case 'PORTFOLIO':
      return ['overview'];
    case 'HOLDING':
      return ['holding'];
    case 'TRADE':
      return ['trade'];
    case 'ASSET':
      return ['holding', 'trade'];
    default:
      return [];
  }
}

/** 剔除不再合法的模块勾选（切换来源表/粒度时防呆）。 */
export function pruneModuleKeys(moduleKeys: readonly string[], grain: string | null | undefined): string[] {
  const allowed = new Set(allowedModulesForGrain(grain));
  return moduleKeys.filter((moduleKey) => allowed.has(moduleKey));
}

const METRIC_CODE_PATTERN = /^[a-z][a-z0-9_]*$/;

/** 由 CK 物理列推荐建议中文名、格式与取值类型（仅填充空字段，不覆盖用户输入）。 */
export function suggestFromColumn(
  column: CkColumnInfoDto | null | undefined,
): { metricName: string; formatType: string; valueType: string } {
  const name = column?.comment?.trim() ?? '';
  const dataType = column?.dataType ?? '';
  if (/Date|DateTime/i.test(dataType)) {
    return { metricName: name, formatType: 'DATE', valueType: 'DATE' };
  }
  if (/Decimal|Int|Float|Double|Bigint/i.test(dataType)) {
    return { metricName: name, formatType: 'NUMBER', valueType: 'DECIMAL' };
  }
  return { metricName: name, formatType: 'TEXT', valueType: 'TEXT' };
}

/** 指标表单强校验：返回错误提示，null 表示通过。 */
export function validateMetricForm(form: SaveAdminMetricPayload): string | null {
  if (!METRIC_CODE_PATTERN.test(form.metricCode)) {
    return '指标编码必须为小写字母开头的字母数字下划线';
  }
  if (!form.metricName.trim()) {
    return '指标名称不能为空';
  }
  if (!form.categoryCode.trim() || !form.categoryName.trim()) {
    return '类别编码与类别名称不能为空';
  }
  if (!form.sourceGroup.trim()) {
    return '来源分组不能为空';
  }
  if (form.metricKind === 'DIRECT_COLUMN' && (!form.sourceTable || !form.sourceColumn)) {
    return '直连列指标必须选择来源表与物理列';
  }
  if (!FORMAT_TYPE_OPTIONS.includes(form.formatType as (typeof FORMAT_TYPE_OPTIONS)[number])) {
    return '展示格式非法';
  }
  if (allowedModulesForGrain(form.entityGrain).length === 0) {
    return '实体粒度非法';
  }
  return null;
}

/** SYSTEM 模板表单强校验：趋势列必须是展示列子集且至少 1 个展示列。 */
export function validateSystemTemplateForm(form: SaveSystemTemplatePayload): string | null {
  if (!form.templateName.trim() || form.templateName.trim().length > 64) {
    return '模板名称长度必须在 1~64 字符之间';
  }
  if (form.metricCodes.length < 1) {
    return '至少勾选 1 个展示指标';
  }
  for (const code of form.trendMetricCodes) {
    if (!form.metricCodes.includes(code)) {
      return '默认走势列必须是展示列的子集';
    }
  }
  return null;
}
