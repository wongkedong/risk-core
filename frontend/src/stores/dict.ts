import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { http } from '@/core/http';

/** 字典项 DTO（与后端 DictItemDto 对齐）。 */
export interface DictItemDto {
  id: number;
  dictType: string;
  dictCode: string;
  dictLabel: string;
  sortOrder: number;
  enabled: number;
  remark: string | null;
  updatedAt: string | null;
}

/** 字典分组 DTO（与后端 DictGroupDto 对齐）。 */
export interface DictGroupDto {
  dictType: string;
  items: DictItemDto[];
}

/** 字典索引：dictType -> dictCode -> dictLabel。 */
export type DictIndex = ReadonlyMap<string, ReadonlyMap<string, string>>;

/** 渲染层翻译函数签名（组件经 props 注入，保持零 Store 耦合）。 */
export type DictTranslate = (
  dictType: string,
  rawCode: string | null | undefined,
) => string;

/** 纯函数：按分组列表构建 dictType -> dictCode -> dictLabel 索引（同码后者覆盖）。 */
export function buildDictIndex(groups: readonly DictGroupDto[]): DictIndex {
  const index = new Map<string, Map<string, string>>();
  for (const group of groups ?? []) {
    if (!group || !group.dictType) {
      continue;
    }
    let codes = index.get(group.dictType);
    if (!codes) {
      codes = new Map<string, string>();
      index.set(group.dictType, codes);
    }
    for (const item of group.items ?? []) {
      if (item && item.dictCode) {
        codes.set(item.dictCode, item.dictLabel);
      }
    }
  }
  return index;
}

/** 纯函数：空值返回 '--'，未命中字典优雅回退原始码值。 */
export function translateWithIndex(
  index: DictIndex,
  dictType: string,
  rawCode: string | null | undefined,
): string {
  if (rawCode === null || rawCode === undefined || String(rawCode).trim() === '') {
    return '--';
  }
  const label = index.get(dictType)?.get(rawCode);
  return label ?? rawCode;
}

/** 全局字典 Store：登录后一次拉取全量启用字典，渲染层统一翻译。 */
export const useDictStore = defineStore('dict', () => {
  const groups = ref<DictGroupDto[]>([]);
  const loaded = ref(false);
  const loading = ref(false);

  const index = computed<DictIndex>(() => buildDictIndex(groups.value));

  /** 供页面层传给纯展示组件的翻译函数（依赖响应式字典索引）。 */
  const translateDict: DictTranslate = (dictType, rawCode) =>
    translateWithIndex(index.value, dictType, rawCode);

  /** 登录后首次进入主框架时调用；已加载或加载中则幂等跳过。 */
  async function ensureLoaded(): Promise<void> {
    if (loaded.value || loading.value) {
      return;
    }
    await reload();
  }

  /** 强制重新拉取字典（管理端写操作后调用，热生效）。 */
  async function reload(): Promise<void> {
    if (loading.value) {
      return;
    }
    loading.value = true;
    try {
      const data = await http.get<DictGroupDto[]>('/meta/dicts');
      groups.value = data ?? [];
      loaded.value = true;
    } finally {
      loading.value = false;
    }
  }

  /** 退出登录时清空内存态。 */
  function reset(): void {
    groups.value = [];
    loaded.value = false;
  }

  return {
    groups,
    loaded,
    loading,
    index,
    translateDict,
    ensureLoaded,
    reload,
    reset,
  };
});
