import { beforeEach, describe, expect, it, vi } from 'vitest';

const elMessageMock = vi.hoisted(() => ({ warning: vi.fn(), error: vi.fn() }));

vi.mock('element-plus', () => ({ ElMessage: elMessageMock }));

import {
  downloadBlobFile,
  parseContentDispositionFilename,
  resolveDownloadErrorMessage,
} from '../fileDownload';

function jsonResponse(body: unknown, status: number): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: new Headers({ 'content-type': 'application/json;charset=UTF-8' }),
    blob: async () => new Blob([JSON.stringify(body)], { type: 'application/json' }),
  } as Response;
}

describe('core/fileDownload 文件名解析', () => {
  it('优先解析 RFC 5987 filename* 并做 URL 解码', () => {
    expect(parseContentDispositionFilename(
      "attachment; filename*=UTF-8''overview_2026-01-01.csv",
    )).toBe('overview_2026-01-01.csv');
    expect(parseContentDispositionFilename(
      "attachment; filename*=UTF-8''%E5%85%A8%E9%87%8F%E5%AF%BC%E5%87%BA.csv",
    )).toBe('全量导出.csv');
  });

  it('兼容普通引号文件名与裸文件名，缺失返回 null', () => {
    expect(parseContentDispositionFilename('attachment; filename="trade.csv"')).toBe('trade.csv');
    expect(parseContentDispositionFilename('attachment; filename=holding.csv')).toBe('holding.csv');
    expect(parseContentDispositionFilename(null)).toBeNull();
  });
});

describe('core/fileDownload 错误 Blob 拦截', () => {
  beforeEach(() => {
    elMessageMock.warning.mockReset();
    vi.unstubAllGlobals();
  });

  it('429 统一提示当前导出任务较多，不触发浏览器下载', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => jsonResponse({ message: 'too many' }, 429)));

    await downloadBlobFile('/api/analytics/overview/export', { portIds: ['P1'] });

    expect(elMessageMock.warning).toHaveBeenCalledWith('当前导出任务较多，请稍后再试');
    expect(globalThis.document).toBeUndefined();
  });

  it('400 超限读取后端 message 轻提示，Content-Type 为 JSON 的 200 响应也不下载', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => jsonResponse(
      { message: '导出数据超过 50,000 行上限，请缩小日期或组合范围' }, 400,
    )));

    await downloadBlobFile('/api/analytics/overview/export');
    expect(elMessageMock.warning).toHaveBeenCalledWith(
      '导出数据超过 50,000 行上限，请缩小日期或组合范围',
    );

    elMessageMock.warning.mockReset();
    vi.stubGlobal('fetch', vi.fn(async () => jsonResponse({ message: '权限不足' }, 200)));
    await downloadBlobFile('/api/analytics/holding/full-assets/export');
    expect(elMessageMock.warning).toHaveBeenCalledWith('权限不足');
  });

  it('403 优先使用后端 message，空 message 回退权限不足', () => {
    expect(resolveDownloadErrorMessage(403, '无权访问该组合')).toBe('无权访问该组合');
    expect(resolveDownloadErrorMessage(403, null)).toBe('权限不足');
    expect(resolveDownloadErrorMessage(500, '')).toBe('导出失败，请稍后重试');
  });
});
