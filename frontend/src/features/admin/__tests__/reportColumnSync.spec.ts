import { describe, expect, it } from 'vitest';
import {
  defaultFormatType,
  mergeColumnsFromDryRun,
} from '../reportColumnSync';
import type { InferredColumnDto, ReportColumnDef } from '../reportTypes';

function inferred(
  columnKey: string,
  inferredFormatType: string,
): InferredColumnDto {
  return {
    columnKey,
    sqlType: inferredFormatType === 'DATE' ? 'Date' : 'Nullable(Float64)',
    inferredFormatType,
    nullable: true,
    precision: 18,
    scale: 2,
  };
}

describe('reportColumnSync 列自动同步纯函数', () => {
  it('保留已有列的中文表头/小数位/字典/显隐，追加新列并清理残留列', () => {
    const current: ReportColumnDef[] = [
      {
        columnKey: 'PORT_ID', title: '组合代码', formatType: 'TEXT',
        decimalPlaces: 0, dictType: null, visible: true,
      },
      {
        columnKey: 'FULL_MV', title: '全价市值(元)', formatType: 'AMOUNT',
        decimalPlaces: 4, dictType: 'CUR_CODE', visible: false,
      },
      {
        columnKey: 'OLD_COL', title: '旧列', formatType: 'TEXT',
        decimalPlaces: 0, dictType: null, visible: true,
      },
    ];
    const result = mergeColumnsFromDryRun(current, [
      inferred('PORT_ID', 'TEXT'),
      inferred('FULL_MV', 'NUMBER'),
      inferred('NEW_MV_PCT', 'NUMBER'),
      inferred('NEW_DATE', 'DATE'),
    ]);

    expect(result.removedKeys).toEqual(['OLD_COL']);
    expect(result.addedKeys).toEqual(['NEW_MV_PCT', 'NEW_DATE']);
    expect(result.columns.map((column) => column.columnKey))
      .toEqual(['PORT_ID', 'FULL_MV', 'NEW_MV_PCT', 'NEW_DATE']);
    expect(result.columns[0]).toEqual(current[0]);
    expect(result.columns[1]).toEqual({
      columnKey: 'FULL_MV', title: '全价市值(元)', formatType: 'AMOUNT',
      decimalPlaces: 4, dictType: 'CUR_CODE', visible: false,
    });
    expect(result.columns[2]).toEqual({
      columnKey: 'NEW_MV_PCT', title: 'NEW_MV_PCT', formatType: 'NUMBER',
      decimalPlaces: 2, dictType: null, visible: true,
    });
    expect(result.columns[3]).toEqual({
      columnKey: 'NEW_DATE', title: 'NEW_DATE', formatType: 'DATE',
      decimalPlaces: 0, dictType: null, visible: true,
    });
    expect(current.map((column) => column.columnKey))
      .toEqual(['PORT_ID', 'FULL_MV', 'OLD_COL']);
  });

  it('列键大小写不敏感匹配，未知推演类型回退 TEXT', () => {
    const current: ReportColumnDef[] = [
      {
        columnKey: 'SEC_ID', title: '证券代码', formatType: 'TEXT',
        decimalPlaces: 0, dictType: null, visible: true,
      },
    ];
    const result = mergeColumnsFromDryRun(current, [
      inferred('sec_id', 'TEXT'),
      inferred('FLAG', 'UNKNOWN'),
    ]);

    expect(result.removedKeys).toEqual([]);
    expect(result.addedKeys).toEqual(['FLAG']);
    expect(result.columns.map((column) => column.columnKey)).toEqual(['SEC_ID', 'FLAG']);
    expect(result.columns[0].title).toBe('证券代码');
    expect(result.columns[1].formatType).toBe('TEXT');
    expect(result.columns[1].decimalPlaces).toBe(0);
  });

  it('试运行结果无列时清理全部旧列并给出提示清单', () => {
    const result = mergeColumnsFromDryRun([
      {
        columnKey: 'A', title: 'A', formatType: 'TEXT',
        decimalPlaces: 0, dictType: null, visible: true,
      },
      {
        columnKey: 'B', title: 'B', formatType: 'NUMBER',
        decimalPlaces: 2, dictType: null, visible: true,
      },
    ], []);

    expect(result.columns).toEqual([]);
    expect(result.addedKeys).toEqual([]);
    expect(result.removedKeys).toEqual(['A', 'B']);
  });

  it('defaultFormatType 仅放行 DATE/NUMBER/TEXT，其余回退 TEXT', () => {
    expect(defaultFormatType('NUMBER')).toBe('NUMBER');
    expect(defaultFormatType('date')).toBe('DATE');
    expect(defaultFormatType('STRING')).toBe('TEXT');
    expect(defaultFormatType(null)).toBe('TEXT');
  });
});
