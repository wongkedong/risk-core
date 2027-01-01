import type { Component } from 'vue';
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import AppShell from '@/components/AppShell.vue';
import { getDefaultHomePath, getMenuGroups } from '@/core/navigation';
import LoginPage from '@/features/auth/LoginPage.vue';
import HoldingPage from '@/features/holding/HoldingPage.vue';
import OverviewPage from '@/features/overview/OverviewPage.vue';
import TradePage from '@/features/trade/TradePage.vue';
import { useAuthStore } from '@/stores/auth';
import { useContextStore } from '@/stores/context';

/** 菜单项 key -> 业务页面组件；新增子菜单时只需在此注册对应页面。 */
const MENU_COMPONENTS: Record<string, Component> = {
  overview: OverviewPage,
  holding: HoldingPage,
  trade: TradePage,
};

const menuRoutes: RouteRecordRaw[] = getMenuGroups().flatMap((group) =>
  group.children.map((item) => {
    const component = MENU_COMPONENTS[item.key];
    if (!component) {
      throw new Error(`Missing route component for menu key: ${item.key}`);
    }
    return {
      path: item.path,
      name: item.key,
      component,
      meta: {
        title: item.label,
        menuKey: item.key,
        contextMode: item.contextMode,
      },
    };
  }),
);

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: LoginPage,
    meta: { title: '登录', public: true },
  },
  {
    path: '/',
    component: AppShell,
    children: [
      { path: '', redirect: () => getDefaultHomePath() },
      ...menuRoutes,
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: () => getDefaultHomePath() },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach(async (to) => {
  const authStore = useAuthStore();
  if (to.meta.public === true) {
    return to.path === '/login' && authStore.isAuthenticated() ? getDefaultHomePath() : true;
  }
  if (!authStore.isAuthenticated()) {
    return { path: '/login', query: to.path === '/' ? {} : { redirect: to.fullPath } };
  }
  const contextStore = useContextStore();
  if (!contextStore.initialized && !contextStore.loading) {
    try {
      await contextStore.bootstrapContext();
    } catch {
      // core/http.ts 已统一提示错误，允许进入主框架
    }
  }
  if (!authStore.isAuthenticated()) {
    return { path: '/login' };
  }
  return true;
});

router.afterEach((to) => {
  const title = to.meta.title;
  document.title = typeof title === 'string'
    ? `${title} - 风险绩效分析系统`
    : '风险绩效分析系统';
});

export default router;
