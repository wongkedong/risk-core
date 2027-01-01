import { describe, expect, it } from 'vitest';
import { buildHoldingsCsv } from '../csvExport';
import type { HoldingItemDto } from '../types';

function makeItem(overrides: Partial<HoldingItemDto> = {}): HoldingItemDto {
  return {
    portId: 'P001',
    validDate: '2026-03-31',
    secId: '000001',
    secName: '测试证券',
    penetrateType: '股票',
    accountClassType: '交易性金融资产',
    holdingAmount: '1234.5',
    fullPrice: 12.3456,
    fullMv: '12345.678',
    netCost: null,
    totalGl: 100,
    urGl: -50,
    rGl: 0,
    ccy: 'CNY',
    ...overrides,
  };
}

describe('features/holding/csvExport', () => {
  it('包含 UTF-8 BOM 头、中文表头与确定性数值格式', () => {
    const csv = buildHoldingsCsv([makeItem()]);
    const lines = csv.split('\r\n');

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(lines).toHaveLength(2);
    expect(lines[0].startsWith('\uFEFF证券代码,证券名称,穿透类型')).toBe(true);
    expect(lines[1]).toBe(
      '000001,测试证券,股票,交易性金融资产,1234.50,12.35,12345.68,,100.00,-50.00,0.00,CNY',
    );
  });

  it('按 RFC 4180 转义逗号、双引号与换行', () => {
    const csv = buildHoldingsCsv([
      makeItem({ secName: '沪深,300"A"' }),
      makeItem({ secName: '第一行\n第二行' }),
    ]);
    const lines = csv.split('\r\n');

    expect(lines[1]).toContain('"沪深,300""A"""');
    expect(csv).toContain('"第一行\n第二行"');
  });

  it('空值输出为空单元格，空数组仅保留表头', () => {
    const csv = buildHoldingsCsv([
      makeItem({ secId: null, secName: '   ', netCost: undefined }),
    ]);
    const line = csv.split('\r\n')[1];

    expect(line.startsWith(',,股票,交易性金融资产,')).toBe(true);
    expect(buildHoldingsCsv([])).toBe(
      '\uFEFF证券代码,证券名称,穿透类型,会计分类,持仓数量,全价,全价市值,净成本,总盈亏,浮盈亏,已实现盈亏,币种',
    );
  });
});
