import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { buildDictIndex, translateWithIndex, useDictStore, type DictGroupDto } from '../dict';

vi.mock('@/core/http', () => ({
  http: {
    get: vi.fn(),
  },
}));

import { http } from '@/core/http';

const mockGet = vi.mocked(http.get);

const GROUPS: DictGroupDto[] = [
  {
    dictType: 'TRAN_SIDE',
    items: [
      { id: 1, dictType: 'TRAN_SIDE', dictCode: 'T01', dictLabel: '买入', sortOrder: 1, enabled: 1, remark: null, updatedAt: null },
      { id: 2, dictType: 'TRAN_SIDE', dictCode: 'T02', dictLabel: '卖出', sortOrder: 2, enabled: 1, remark: null, updatedAt: null },
    ],
  },
  {
    dictType: 'PENETRATE_TYPE',
    items: [
      { id: 3, dictType: 'PENETRATE_TYPE', dictCode: '00', dictLabel: '直投不可穿透', sortOrder: 1, enabled: 1, remark: null, updatedAt: null },
    ],
  },
];

describe('stores/dict 纯函数翻译', () => {
  it('命中字典时返回中文标签', () => {
    const index = buildDictIndex(GROUPS);
    expect(translateWithIndex(index, 'TRAN_SIDE', 'T01')).toBe('买入');
    expect(translateWithIndex(index, 'TRAN_SIDE', 'T02')).toBe('卖出');
    expect(translateWithIndex(index, 'PENETRATE_TYPE', '00')).toBe('直投不可穿透');
  });

  it('空值统一返回 --', () => {
    const index = buildDictIndex(GROUPS);
    expect(translateWithIndex(index, 'TRAN_SIDE', null)).toBe('--');
    expect(translateWithIndex(index, 'TRAN_SIDE', undefined)).toBe('--');
    expect(translateWithIndex(index, 'TRAN_SIDE', '   ')).toBe('--');
    expect(translateWithIndex(index, 'TRAN_SIDE', '')).toBe('--');
  });

  it('未命中字典或未知字典类型优雅回退原始码值', () => {
    const index = buildDictIndex(GROUPS);
    expect(translateWithIndex(index, 'TRAN_SIDE', 'T99')).toBe('T99');
    expect(translateWithIndex(index, 'UNKNOWN_TYPE', 'ABC')).toBe('ABC');
  });

  it('buildDictIndex 忽略空分组键并保留空字典类型占位', () => {
    const index = buildDictIndex([
      { dictType: '', items: GROUPS[0].items },
      { dictType: 'CUR_CODE', items: [] },
      ...GROUPS,
    ]);
    expect(index.size).toBe(3);
    expect(index.get('CUR_CODE')?.size).toBe(0);
    expect(index.get('TRAN_SIDE')?.get('T01')).toBe('买入');
  });
});

describe('stores/dict 全局字典 Store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    mockGet.mockReset();
  });

  it('ensureLoaded 拉取一次并支持翻译，重复调用幂等', async () => {
    mockGet.mockResolvedValue(GROUPS);
    const store = useDictStore();

    await store.ensureLoaded();
    await store.ensureLoaded();

    expect(mockGet).toHaveBeenCalledTimes(1);
    expect(mockGet).toHaveBeenCalledWith('/meta/dicts');
    expect(store.loaded).toBe(true);
    expect(store.translateDict('TRAN_SIDE', 'T01')).toBe('买入');
  });

  it('reload 强制刷新后翻译立即生效（管理端写后热更新）', async () => {
    mockGet.mockResolvedValue(GROUPS);
    const store = useDictStore();
    await store.ensureLoaded();
    expect(store.translateDict('TRAN_SIDE', 'T09')).toBe('T09');

    mockGet.mockResolvedValue([
      {
        dictType: 'TRAN_SIDE',
        items: [
          { id: 9, dictType: 'TRAN_SIDE', dictCode: 'T09', dictLabel: '收息', sortOrder: 9, enabled: 1, remark: null, updatedAt: null },
        ],
      },
    ]);
    await store.reload();

    expect(mockGet).toHaveBeenCalledTimes(2);
    expect(store.translateDict('TRAN_SIDE', 'T09')).toBe('收息');
  });

  it('接口返回异常数据时安全降级为空索引并回退原码', async () => {
    mockGet.mockResolvedValue(undefined);
    const store = useDictStore();

    await store.ensureLoaded();

    expect(store.groups).toEqual([]);
    expect(store.translateDict('TRAN_SIDE', 'T01')).toBe('T01');
  });

  it('reset 清空内存态后可重新加载', async () => {
    mockGet.mockResolvedValue(GROUPS);
    const store = useDictStore();
    await store.ensureLoaded();
    store.reset();

    expect(store.loaded).toBe(false);
    await store.ensureLoaded();
    expect(mockGet).toHaveBeenCalledTimes(2);
  });
});
