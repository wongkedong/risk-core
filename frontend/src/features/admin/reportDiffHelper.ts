export type SqlDiffMarker = 'ADDED' | 'REMOVED' | 'SAME';

export interface SqlDiffLine {
  marker: SqlDiffMarker;
  oldLineNo: number | null;
  newLineNo: number | null;
  text: string;
}

export interface SqlDiffSummary {
  added: number;
  removed: number;
  same: number;
}

/** 规范化 SQL 行：统一换行符并忽略文件末尾空行。 */
export function splitSqlLines(sql: string | null | undefined): string[] {
  if (sql === null || sql === undefined) {
    return [];
  }
  const lines = sql.replace(/\r\n?/g, '\n').split('\n');
  while (lines.length > 0 && lines[lines.length - 1] === '') {
    lines.pop();
  }
  return lines;
}

/** 轻量 LCS 行级差异：按原始顺序标注 ADDED / REMOVED / SAME 行。 */
export function diffSqlLines(
  oldSql: string | null | undefined,
  newSql: string | null | undefined,
): SqlDiffLine[] {
  const oldLines = splitSqlLines(oldSql);
  const newLines = splitSqlLines(newSql);
  const rows = oldLines.length;
  const cols = newLines.length;
  const lcs: number[][] = Array.from({ length: rows + 1 }, () =>
    new Array<number>(cols + 1).fill(0));
  for (let i = rows - 1; i >= 0; i -= 1) {
    for (let j = cols - 1; j >= 0; j -= 1) {
      lcs[i][j] = oldLines[i] === newLines[j]
        ? lcs[i + 1][j + 1] + 1
        : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
    }
  }
  const result: SqlDiffLine[] = [];
  let i = 0;
  let j = 0;
  while (i < rows && j < cols) {
    if (oldLines[i] === newLines[j]) {
      result.push({ marker: 'SAME', oldLineNo: i + 1, newLineNo: j + 1, text: oldLines[i] });
      i += 1;
      j += 1;
    } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
      result.push({ marker: 'REMOVED', oldLineNo: i + 1, newLineNo: null, text: oldLines[i] });
      i += 1;
    } else {
      result.push({ marker: 'ADDED', oldLineNo: null, newLineNo: j + 1, text: newLines[j] });
      j += 1;
    }
  }
  while (i < rows) {
    result.push({ marker: 'REMOVED', oldLineNo: i + 1, newLineNo: null, text: oldLines[i] });
    i += 1;
  }
  while (j < cols) {
    result.push({ marker: 'ADDED', oldLineNo: null, newLineNo: j + 1, text: newLines[j] });
    j += 1;
  }
  return result;
}

/** 统计 SQL 行级差异数量，供 UI 展示增删行数。 */
export function summarizeSqlDiff(lines: readonly SqlDiffLine[]): SqlDiffSummary {
  const summary: SqlDiffSummary = { added: 0, removed: 0, same: 0 };
  for (const line of lines) {
    if (line.marker === 'ADDED') summary.added += 1;
    else if (line.marker === 'REMOVED') summary.removed += 1;
    else summary.same += 1;
  }
  return summary;
}
