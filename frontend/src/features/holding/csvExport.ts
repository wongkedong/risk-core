import { formatNumber } from '@/core/format';
import type { HoldingItemDto } from './types';

interface CsvColumn {
  header: string;
  value: (row: HoldingItemDto) => string;
}

function csvText(val: string | null | undefined): string {
  return val === null || val === undefined ? '' : val.trim();
}

function csvNumber(val: HoldingItemDto['fullMv']): string {
  const formatted = formatNumber(val, 2);
  return formatted === '--' ? '' : formatted.replace(/,/g, '');
}

function escapeCell(cell: string): string {
  return /[",\r\n]/.test(cell) ? `"${cell.replace(/"/g, '""')}"` : cell;
}

const CSV_COLUMNS: CsvColumn[] = [
  { header: '证券代码', value: (row) => csvText(row.secId) },
  { header: '证券名称', value: (row) => csvText(row.secName) },
  { header: '穿透类型', value: (row) => csvText(row.penetrateType) },
  { header: '会计分类', value: (row) => csvText(row.accountClassType) },
  { header: '持仓数量', value: (row) => csvNumber(row.holdingAmount) },
  { header: '全价', value: (row) => csvNumber(row.fullPrice) },
  { header: '全价市值', value: (row) => csvNumber(row.fullMv) },
  { header: '净成本', value: (row) => csvNumber(row.netCost) },
  { header: '总盈亏', value: (row) => csvNumber(row.totalGl) },
  { header: '浮盈亏', value: (row) => csvNumber(row.urGl) },
  { header: '已实现盈亏', value: (row) => csvNumber(row.rGl ?? row.rgl) },
  { header: '币种', value: (row) => csvText(row.ccy) },
];

/** 生成带 UTF-8 BOM 与 RFC 4180 转义的持仓 CSV 全文。 */
export function buildHoldingsCsv(items: HoldingItemDto[]): string {
  const header = CSV_COLUMNS.map((col) => escapeCell(col.header)).join(',');
  const lines = items.map((row) => (
    CSV_COLUMNS.map((col) => escapeCell(col.value(row))).join(',')
  ));
  return `\uFEFF${[header, ...lines].join('\r\n')}`;
}

/** 触发浏览器下载当前持仓 CSV。 */
export function exportHoldingsCsv(
  items: HoldingItemDto[],
  portId: string,
  bizDate: string,
): void {
  const blob = new Blob([buildHoldingsCsv(items)], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `holdings_${portId}_${bizDate}.csv`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
