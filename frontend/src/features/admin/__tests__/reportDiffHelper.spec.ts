import { describe, expect, it } from 'vitest';
import {
  diffSqlLines,
  splitSqlLines,
  summarizeSqlDiff,
} from '../reportDiffHelper';

describe('reportDiffHelper SQL 行级差异', () => {
  it('完全相同 SQL 全部标记 SAME 并保留新旧行号', () => {
    const sql = 'SELECT PORT_ID\nFROM vw_tag_val_pt_detail\nLIMIT 100';
    const lines = diffSqlLines(sql, sql);

    expect(lines).toHaveLength(3);
    expect(lines.every((line) => line.marker === 'SAME')).toBe(true);
    expect(lines[0]).toEqual({
      marker: 'SAME', oldLineNo: 1, newLineNo: 1, text: 'SELECT PORT_ID',
    });
    expect(summarizeSqlDiff(lines)).toEqual({ added: 0, removed: 0, same: 3 });
  });

  it('新增行标记 ADDED 且 oldLineNo 为空', () => {
    const oldSql = 'SELECT PORT_ID, FULL_MV\nFROM vw_tag_val_pt_detail';
    const newSql = 'SELECT PORT_ID, FULL_MV, FULL_MV * 100 AS FULL_MV_X100\nFROM vw_tag_val_pt_detail';
    const lines = diffSqlLines(oldSql, newSql);

    expect(lines.map((line) => line.marker)).toEqual(['REMOVED', 'ADDED', 'SAME']);
    const added = lines.find((line) => line.marker === 'ADDED');
    expect(added).toEqual({
      marker: 'ADDED',
      oldLineNo: null,
      newLineNo: 1,
      text: 'SELECT PORT_ID, FULL_MV, FULL_MV * 100 AS FULL_MV_X100',
    });
    expect(summarizeSqlDiff(lines)).toEqual({ added: 1, removed: 1, same: 1 });
  });

  it('删除行标记 REMOVED 且 newLineNo 为空', () => {
    const oldSql = 'SELECT A\nSELECT B\nSELECT C';
    const newSql = 'SELECT A\nSELECT C';
    const lines = diffSqlLines(oldSql, newSql);

    expect(lines.map((line) => line.marker)).toEqual(['SAME', 'REMOVED', 'SAME']);
    const removed = lines.find((line) => line.marker === 'REMOVED');
    expect(removed?.oldLineNo).toBe(2);
    expect(removed?.newLineNo).toBeNull();
  });

  it('新增独立行且兼容 CRLF 换行与忽略末尾空行', () => {
    const oldSql = 'SELECT PORT_ID\r\nFROM vw_tag_val_pt_detail\r\n';
    const newSql = 'SELECT PORT_ID\r\nFROM vw_tag_val_pt_detail\r\nWHERE PORT_ID IN (:portIds)\r\n';
    const lines = diffSqlLines(oldSql, newSql);

    expect(splitSqlLines(oldSql)).toEqual(['SELECT PORT_ID', 'FROM vw_tag_val_pt_detail']);
    expect(lines.map((line) => line.marker)).toEqual(['SAME', 'SAME', 'ADDED']);
    const added = lines.find((line) => line.marker === 'ADDED');
    expect(added?.newLineNo).toBe(3);
    expect(added?.oldLineNo).toBeNull();
  });

  it('空值与空 SQL 安全返回空数组', () => {
    expect(splitSqlLines(null)).toEqual([]);
    expect(diffSqlLines(null, 'SELECT 1')).toEqual([
      { marker: 'ADDED', oldLineNo: null, newLineNo: 1, text: 'SELECT 1' },
    ]);
    expect(diffSqlLines('SELECT 1', null)).toEqual([
      { marker: 'REMOVED', oldLineNo: 1, newLineNo: null, text: 'SELECT 1' },
    ]);
    expect(diffSqlLines('', '')).toEqual([]);
    expect(summarizeSqlDiff([])).toEqual({ added: 0, removed: 0, same: 0 });
  });
});
