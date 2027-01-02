import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { http } from '@/core/http';
import {
  findMenuInGroups,
  getMenuGroups,
  mergeUnifiedMenus,
  type DynamicReportMenu,
  type MainMenuGroup,
  type MenuLookupResult,
} from '@/core/navigation';

/** 全局导航 Store：原生菜单与已发布 SQL 台账统一合并，支持发布/回滚后热刷新。 */
export const useNavigationStore = defineStore('navigation', () => {
  const dynamicMenus = ref<DynamicReportMenu[]>([]);
  const loaded = ref(false);
  const loading = ref(false);

  const menuGroups = computed<MainMenuGroup[]>(() =>
    mergeUnifiedMenus(getMenuGroups(), dynamicMenus.value));

  function findMenu(path: string): MenuLookupResult | null {
    return findMenuInGroups(menuGroups.value, path);
  }

  /** 强制重新拉取已发布 SQL 台账菜单并即时合并（管理端发布/下线/回滚后调用）。 */
  async function reloadDynamicMenus(): Promise<void> {
    if (loading.value) {
      return;
    }
    loading.value = true;
    try {
      const menus = await http.get<DynamicReportMenu[]>('/reports/menus');
      dynamicMenus.value = (menus ?? []).filter((menu) =>
        Boolean(menu && menu.reportCode && menu.routePath));
      loaded.value = true;
    } finally {
      loading.value = false;
    }
  }

  /** 登录进入主框架时调用一次，已加载或加载中幂等跳过。 */
  async function ensureLoaded(): Promise<void> {
    if (loaded.value || loading.value) {
      return;
    }
    await reloadDynamicMenus();
  }

  /** 退出登录或切换账号时清空内存态。 */
  function reset(): void {
    dynamicMenus.value = [];
    loaded.value = false;
    loading.value = false;
  }

  return {
    dynamicMenus,
    loaded,
    loading,
    menuGroups,
    findMenu,
    reloadDynamicMenus,
    ensureLoaded,
    reset,
  };
});
