import type { InferredColumnDto, ReportColumnDef } from './reportTypes';

export interface ColumnSyncResult {
  columns: ReportColumnDef[];
  addedKeys: string[];
  removedKeys: string[];
}

/** 按试运行推演类型映射默认展示格式（未知类型回退 TEXT）。 */
export function defaultFormatType(inferredFormatType: string | null | undefined): string {
  const normalized = (inferredFormatType ?? '').trim().toUpperCase();
  if (normalized === 'DATE' || normalized === 'NUMBER' || normalized === 'TEXT') {
    return normalized;
  }
  return 'TEXT';
}

function defaultDecimalPlaces(formatType: string): number {
  return formatType === 'NUMBER' ? 2 : 0;
}

/**
 * 纯函数：按试运行推演列合并同步列配置。
 * - 已存在列：保留原有中文表头、格式、小数位、字典绑定与显隐，保持原顺序；
 * - 新列：自动追加至末尾并按推演类型赋默认 formatType；
 * - 已从 SQL 删除的旧列：自动清理并在 removedKeys 中返回提示。
 */
export function mergeColumnsFromDryRun(
  current: readonly ReportColumnDef[],
  inferred: readonly InferredColumnDto[],
): ColumnSyncResult {
  const incoming = inferred ?? [];
  const incomingKeys = new Set(incoming.map((item) => item.columnKey.toUpperCase()));
  const existingByKey = new Map<string, ReportColumnDef>();
  const columns: ReportColumnDef[] = [];
  const removedKeys: string[] = [];
  for (const column of current ?? []) {
    const key = column.columnKey.toUpperCase();
    if (!incomingKeys.has(key)) {
      removedKeys.push(column.columnKey);
      continue;
    }
    if (existingByKey.has(key)) {
      continue;
    }
    const preserved: ReportColumnDef = { ...column };
    existingByKey.set(key, preserved);
    columns.push(preserved);
  }
  const addedKeys: string[] = [];
  for (const item of incoming) {
    const key = item.columnKey.toUpperCase();
    if (existingByKey.has(key)) {
      continue;
    }
    const formatType = defaultFormatType(item.inferredFormatType);
    const created: ReportColumnDef = {
      columnKey: item.columnKey,
      title: item.columnKey,
      formatType,
      decimalPlaces: defaultDecimalPlaces(formatType),
      dictType: null,
      visible: true,
    };
    existingByKey.set(key, created);
    columns.push(created);
    addedKeys.push(item.columnKey);
  }
  return { columns, addedKeys, removedKeys };
}
