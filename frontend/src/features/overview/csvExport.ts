import { formatDate, formatMetricValue } from '@/core/format';
import type { MetricDefDto } from '@/core/metricGrouping';
import type { OverviewMetricRow } from './types';

function escapeCell(cell: string): string {
  return /[",\r\n]/.test(cell) ? `"${cell.replace(/"/g, '""')}"` : cell;
}

function resolveColumns(catalog: MetricDefDto[], selectedCodes: string[]): MetricDefDto[] {
  const byCode = new Map(catalog.map((def) => [def.metricCode, def]));
  const columns: MetricDefDto[] = [];
  for (const code of selectedCodes) {
    const def = byCode.get(code);
    if (def) {
      columns.push(def);
    }
  }
  return columns;
}

function metricCell(row: OverviewMetricRow, def: MetricDefDto): string {
  const item = row.items?.find((entry) => entry.metricCode === def.metricCode);
  return formatMetricValue(
    item?.numericValue ?? null,
    item?.textValue ?? null,
    def.formatType,
    def.decimalPlaces,
    def.unit,
  );
}

/** 生成带 UTF-8 BOM 与 RFC 4180 转义的产品总览 CSV 全文。 */
export function buildOverviewCsv(
  rows: OverviewMetricRow[],
  catalog: MetricDefDto[],
  selectedCodes: string[],
  showDateColumn: boolean,
): string {
  const columns = resolveColumns(catalog, selectedCodes);
  const headers = ['产品名称', ...(showDateColumn ? ['统计日期'] : []), ...columns.map((c) => c.metricName)];
  const lines = rows.map((row) => {
    const cells = [
      row.portName || row.portId,
      ...(showDateColumn ? [formatDate(row.bizDate)] : []),
      ...columns.map((def) => metricCell(row, def)),
    ];
    return cells.map((cell) => escapeCell(cell)).join(',');
  });
  return `\uFEFF${[headers.map(escapeCell).join(','), ...lines].join('\r\n')}`;
}

/** 触发浏览器下载当前总览表格 CSV。 */
export function exportOverviewCsv(
  rows: OverviewMetricRow[],
  catalog: MetricDefDto[],
  selectedCodes: string[],
  showDateColumn: boolean,
  filename = 'overview.csv',
): void {
  const blob = new Blob(
    [buildOverviewCsv(rows, catalog, selectedCodes, showDateColumn)],
    { type: 'text/csv;charset=utf-8;' },
  );
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
