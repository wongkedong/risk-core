import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import {
  getMenuGroups,
  mergeUnifiedMenus,
  type DynamicReportMenu,
  type MainMenuGroup,
} from '@/core/navigation';

vi.mock('@/core/http', () => ({
  http: {
    get: vi.fn(),
  },
}));

import { http } from '@/core/http';
import { useNavigationStore } from '../navigation';

const mockGet = vi.mocked(http.get);

function reportMenu(overrides: Partial<DynamicReportMenu>): DynamicReportMenu {
  return {
    menuCode: 'report:report_a',
    menuName: '示例台账',
    menuType: 'SQL_REPORT',
    groupKey: 'INVESTMENT_ANALYSIS',
    parentMenuKey: 'ledger-reports',
    routePath: '/reports/report_a',
    contextMode: 'portfolio-date',
    permissionCode: 'menu:report:report_a',
    sortOrder: 10,
    reportCode: 'report_a',
    dateMode: 'AS_OF_DATE',
    filters: [],
    ...overrides,
  };
}

function sectionChildren(groups: MainMenuGroup[], groupKey: string, sectionKey: string) {
  const group = groups.find((entry) => entry.key === groupKey);
  return group?.sections?.find((section) => section.key === sectionKey)?.children ?? [];
}

describe('core/navigation 统一菜单合并', () => {
  it('按 parentMenuKey 挂载至不同主菜单并按 sortOrder 排序', () => {
    const ledgerLate = reportMenu({
      reportCode: 'ledger_late', menuName: '后挂台账',
      menuCode: 'report:ledger_late', routePath: '/reports/ledger_late', sortOrder: 20,
    });
    const ledgerEarly = reportMenu({
      reportCode: 'ledger_early', menuName: '先挂台账',
      menuCode: 'report:ledger_early', routePath: '/reports/ledger_early', sortOrder: 5,
      permissionCode: 'menu:report:ledger_early',
    });
    const portfolioMounted = reportMenu({
      reportCode: 'portfolio_mounted', menuName: '组合分析挂载台账',
      menuCode: 'report:portfolio_mounted', routePath: '/reports/portfolio_mounted',
      parentMenuKey: 'portfolio-analysis', sortOrder: 15,
    });

    const merged = mergeUnifiedMenus(
      getMenuGroups(), [ledgerLate, ledgerEarly, portfolioMounted],
    );

    expect(sectionChildren(merged, 'invest', 'ledger-reports').map((item) => item.label))
      .toEqual(['先挂台账', '后挂台账']);
    expect(sectionChildren(merged, 'invest', 'portfolio-analysis').map((item) => item.label))
      .toEqual(['产品总览', '组合分析挂载台账', '持仓分析', '交易分析']);
    const mounted = sectionChildren(merged, 'invest', 'ledger-reports')[0];
    expect(mounted.menuType).toBe('SQL_REPORT');
    expect(mounted.contextMode).toBe('portfolio-date');
    expect(mounted.reportCode).toBe('ledger_early');
    expect(mounted.permissionCode).toBe('menu:report:ledger_early');
  });

  it('无已发布台账时自动隐藏空「台账报表」容器且不修改原生注册表', () => {
    const merged = mergeUnifiedMenus(getMenuGroups(), []);
    const sections = merged.find((group) => group.key === 'invest')?.sections ?? [];
    expect(sections.map((section) => section.key)).toEqual(['portfolio-analysis']);
    const registrySections = getMenuGroups().find((group) => group.key === 'invest')?.sections ?? [];
    expect(registrySections.map((section) => section.key)).toEqual([
      'portfolio-analysis', 'ledger-reports',
    ]);
  });

  it('忽略未知 groupKey 的菜单项', () => {
    const ignored = reportMenu({
      groupKey: 'SYSTEM_MANAGEMENT', reportCode: 'bad', routePath: '/reports/bad',
    });
    const merged = mergeUnifiedMenus(getMenuGroups(), [ignored]);
    expect(merged.flatMap((group) => group.children).map((item) => item.path))
      .not.toContain('/reports/bad');
  });
});

describe('stores/navigation 动态菜单 Store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    mockGet.mockReset();
  });

  it('ensureLoaded 仅拉取一次并合并动态台账菜单', async () => {
    const holding = reportMenu({
      reportCode: 'holding_valuation_ledger',
      menuName: '持仓估值核对台账',
      menuCode: 'report:holding_valuation_ledger',
      routePath: '/reports/holding_valuation_ledger',
    });
    mockGet.mockResolvedValue([holding]);
    const store = useNavigationStore();

    await store.ensureLoaded();
    await store.ensureLoaded();

    expect(mockGet).toHaveBeenCalledTimes(1);
    expect(mockGet).toHaveBeenCalledWith('/reports/menus');
    expect(store.loaded).toBe(true);
    expect(sectionChildren(store.menuGroups, 'invest', 'ledger-reports')
      .map((item) => item.label)).toEqual(['持仓估值核对台账']);
    const lookup = store.findMenu('/reports/holding_valuation_ledger');
    expect(lookup?.item.label).toBe('持仓估值核对台账');
    expect(lookup?.item.contextMode).toBe('portfolio-date');
  });

  it('reloadDynamicMenus 支持发布/回滚后热刷新，reset 后可重新加载', async () => {
    mockGet.mockResolvedValue([reportMenu({ reportCode: 'first', routePath: '/reports/first' })]);
    const store = useNavigationStore();
    await store.ensureLoaded();

    mockGet.mockResolvedValue([
      reportMenu({ reportCode: 'second', menuName: '新台账', routePath: '/reports/second' }),
    ]);
    await store.reloadDynamicMenus();

    expect(mockGet).toHaveBeenCalledTimes(2);
    expect(store.findMenu('/reports/first')).toBeNull();
    expect(store.findMenu('/reports/second')?.item.label).toBe('新台账');

    store.reset();
    expect(store.loaded).toBe(false);
    expect(store.findMenu('/reports/second')).toBeNull();
  });
});
