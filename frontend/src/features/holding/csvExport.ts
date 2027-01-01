import { formatDate, formatMetricValue } from '@/core/format';
import type { MetricDefDto } from '@/core/metricGrouping';
import type { FullAssetMetricRow } from './types';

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

function metricCell(row: FullAssetMetricRow, def: MetricDefDto): string {
  const item = row.items?.find((entry) => entry.metricCode === def.metricCode);
  return formatMetricValue(
    item?.numericValue ?? null,
    item?.textValue ?? null,
    def.formatType,
    def.decimalPlaces,
    def.unit,
  );
}

/** 按当前模板列动态生成带 UTF-8 BOM 与 RFC 4180 转义的全量资产 CSV 全文。 */
export function buildFullAssetCsv(
  rows: FullAssetMetricRow[],
  catalog: MetricDefDto[],
  selectedCodes: string[],
): string {
  const columns = resolveColumns(catalog, selectedCodes);
  const headers = [
    '产品名称', '统计日期', '证券名称', '证券代码',
    ...columns.map((def) => def.metricName),
  ];
  const lines = rows.map((row) => {
    const cells = [
      row.portName || row.portId,
      formatDate(row.bizDate),
      row.secName || '',
      row.secId || '',
      ...columns.map((def) => metricCell(row, def)),
    ];
    return cells.map((cell) => escapeCell(cell)).join(',');
  });
  return `\uFEFF${[headers.map((header) => escapeCell(header)).join(','), ...lines].join('\r\n')}`;
}

/** 触发浏览器下载当前全量资产结果集 CSV。 */
export function exportFullAssetCsv(
  rows: FullAssetMetricRow[],
  catalog: MetricDefDto[],
  selectedCodes: string[],
  filename = 'holding_full_assets.csv',
): void {
  const blob = new Blob(
    [buildFullAssetCsv(rows, catalog, selectedCodes)],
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
