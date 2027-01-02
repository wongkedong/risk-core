import type { Component } from 'vue';
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { ElMessage } from 'element-plus';
import AppShell from '@/components/AppShell.vue';
import { getDefaultHomePath, getMenuGroups } from '@/core/navigation';
import { useAuthStore } from '@/stores/auth';
import { useContextStore } from '@/stores/context';
import { useNavigationStore } from '@/stores/navigation';

/** 菜单项 key -> 业务页面懒加载函数；新增子菜单时只需在此注册对应页面。 */
const MENU_COMPONENTS: Record<string, () => Promise<{ default: Component }>> = {
  overview: () => import('@/features/overview/OverviewPage.vue'),
  holding: () => import('@/features/holding/HoldingPage.vue'),
  trade: () => import('@/features/trade/TradePage.vue'),
  'admin-metrics': () => import('@/features/admin/AdminMetricPage.vue'),
  'admin-templates': () => import('@/features/admin/AdminTemplatePage.vue'),
  'admin-dicts': () => import('@/features/admin/AdminDictPage.vue'),
  'admin-reports': () => import('@/features/admin/AdminReportPage.vue'),
  'admin-users': () => import('@/features/admin/AdminUserPage.vue'),
  'admin-audit-logs': () => import('@/features/admin/AdminAuditLogPage.vue'),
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
        requiresAdmin: group.requiresAdmin,
      },
    };
  }),
);

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/features/auth/LoginPage.vue'),
    meta: { title: '登录', public: true },
  },
  {
    path: '/',
    component: AppShell,
    children: [
      { path: '', redirect: () => getDefaultHomePath() },
      ...menuRoutes,
      {
        path: '/reports/:reportCode',
        name: 'report-view',
        component: () => import('@/features/report/LedgerReportView.vue'),
        meta: {
          title: '台账报表',
          contextMode: 'portfolio-date',
          requiresAdmin: false,
        },
      },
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
  // 管理路由守卫：非管理员轻提示并平滑回退产品总览，绝不跳转孤立 403 报错页
  if (to.meta.requiresAdmin === true && !authStore.isAdmin) {
    ElMessage.warning('权限不足，仅管理员可访问');
    return { path: '/portfolio/overview' };
  }
  const navigationStore = useNavigationStore();
  try {
    await navigationStore.ensureLoaded();
  } catch {
    // core/http.ts 已统一提示错误，菜单加载失败不阻断页面进入
  }
  return true;
});

router.afterEach((to) => {
  const navigationStore = useNavigationStore();
  const dynamicLabel = navigationStore.findMenu(to.path)?.item.label;
  const title = dynamicLabel ?? to.meta.title;
  document.title = typeof title === 'string'
    ? `${title} - 风险绩效分析系统`
    : '风险绩效分析系统';
});

export default router;
