import { computed, type Ref } from 'vue';
import { useDictStore } from '@/stores/dict';
import type { AllocationDimension } from './types';

/**
 * 维度 -> 字典类型映射与展示翻译（仅作用于展示层；
 * 筛选/联动/传参给后端必须继续使用原始码值）。
 */
export function useCategoryDict(dimension: Ref<AllocationDimension>) {
  const dictStore = useDictStore();

  const categoryDictType = computed<string | null>(() => {
    if (dimension.value === 'ACCOUNT_CLASS_TYPE') return 'ACCOUNT_CLASS_TYPE';
    if (dimension.value === 'CURRENCY') return 'CUR_CODE';
    return null;
  });

  function displayCategory(category: string | null | undefined): string {
    if (!category) return '--';
    const dictType = categoryDictType.value;
    return dictType ? dictStore.translateDict(dictType, category) : category;
  }

  /** 图表展示名翻译函数（维度无字典时返回 null 维持原码展示）。 */
  function chartLabelFor(): ((category: string) => string) | null {
    return categoryDictType.value
      ? (category: string): string => displayCategory(category)
      : null;
  }

  /** 展示名 -> 原始码值反向映射：图表点击联动回查 rawCode，严禁把中文传给后端。 */
  function buildLabelIndex(categories: readonly string[]): Map<string, string> {
    const map = new Map<string, string>();
    const dictType = categoryDictType.value;
    if (dictType) {
      for (const category of categories) {
        map.set(dictStore.translateDict(dictType, category), category);
      }
    }
    return map;
  }

  return { dictStore, categoryDictType, displayCategory, chartLabelFor, buildLabelIndex };
}
