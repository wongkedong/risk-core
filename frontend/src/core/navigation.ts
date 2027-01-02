export type ContextMode = 'portfolio-date' | 'portfolio-range' | 'none';

export interface ReportMenuFilterDef {
  filterKey: string;
  label: string;
  filterType: string;
  dictType: string | null;
  required?: boolean;
  defaultValue?: string | null;
}

export interface DynamicReportMenu {
  menuCode: string;
  menuName: string;
  menuType: string;
  groupKey: string;
  parentMenuKey: string;
  routePath: string;
  contextMode: string;
  permissionCode: string;
  sortOrder: number;
  reportCode: string;
  dateMode: string;
  filters: ReportMenuFilterDef[];
}

export interface SubMenuItem {
  key: string;
  label: string;
  path: string;
  contextMode: ContextMode;
  menuType?: 'NATIVE' | 'SQL_REPORT';
  permissionCode?: string;
  reportCode?: string;
  dateMode?: string;
  parentMenuKey?: string;
  sortOrder?: number;
  filters?: ReportMenuFilterDef[];
}

export interface MainMenuSection {
  key: string;
  label: string;
  children: SubMenuItem[];
}

export interface MainMenuGroup {
  key: string;
  label: string;
  /** 组内业务域标题（抽屉二级说明，如「组合分析」「基础配置」）。 */
  subTitle: string;
  order: number;
  /** 置true的分组仅管理员可见（「系统管理」），路由 meta.requiresAdmin 同步生效。 */
  requiresAdmin: boolean;
  /** 后端统一菜单 groupKey 映射（如 INVESTMENT_ANALYSIS -> invest）。 */
  menuGroupKey?: string;
  children: SubMenuItem[];
  /** 可选二级分组：同一主分组下并列展示多个业务域（如组合分析/台账报表、基础配置/权限与审计）。 */
  sections?: MainMenuSection[];
}

export interface MenuLookupResult {
  group: MainMenuGroup;
  item: SubMenuItem;
}

const investmentItems: SubMenuItem[] = [
  {
    key: 'overview',
    label: '产品总览',
    path: '/portfolio/overview',
    contextMode: 'portfolio-range',
    sortOrder: 10,
  },
  {
    key: 'holding',
    label: '持仓分析',
    path: '/portfolio/holding',
    contextMode: 'portfolio-range',
    sortOrder: 20,
  },
  {
    key: 'trade',
    label: '交易分析',
    path: '/portfolio/trade',
    contextMode: 'portfolio-range',
    sortOrder: 30,
  },
];

const systemBasicItems: SubMenuItem[] = [
  {
    key: 'admin-metrics',
    label: '指标库管理',
    path: '/admin/metrics',
    contextMode: 'none',
  },
  {
    key: 'admin-templates',
    label: '系统模板管理',
    path: '/admin/templates',
    contextMode: 'none',
  },
  {
    key: 'admin-dicts',
    label: '数据字典管理',
    path: '/admin/dicts',
    contextMode: 'none',
  },
  {
    key: 'admin-reports',
    label: '台账报表管理',
    path: '/admin/reports',
    contextMode: 'none',
  },
];

const systemAuditItems: SubMenuItem[] = [
  {
    key: 'admin-users',
    label: '用户与组合授权',
    path: '/admin/users',
    contextMode: 'none',
  },
  {
    key: 'admin-audit-logs',
    label: '操作审计日志',
    path: '/admin/audit-logs',
    contextMode: 'none',
  },
];

export const INVESTMENT_SECTION_PORTFOLIO = 'portfolio-analysis';
export const INVESTMENT_SECTION_LEDGER = 'ledger-reports';

export const MENU_REGISTRY: readonly MainMenuGroup[] = [
  {
    key: 'invest',
    label: '投资分析',
    subTitle: '组合分析',
    order: 1,
    requiresAdmin: false,
    menuGroupKey: 'INVESTMENT_ANALYSIS',
    children: investmentItems,
    sections: [
      { key: INVESTMENT_SECTION_PORTFOLIO, label: '组合分析', children: investmentItems },
      { key: INVESTMENT_SECTION_LEDGER, label: '台账报表', children: [] },
    ],
  },
  {
    key: 'system',
    label: '系统管理',
    subTitle: '基础配置',
    order: 2,
    requiresAdmin: true,
    children: [...systemBasicItems, ...systemAuditItems],
    sections: [
      { key: 'basic', label: '基础配置', children: systemBasicItems },
      { key: 'security-audit', label: '权限与审计', children: systemAuditItems },
    ],
  },
];

function normalizePath(path: string): string {
  return path.length > 1 ? path.replace(/\/+$/, '') : path;
}

function normalizeContextMode(value: string | undefined): ContextMode {
  if (value === 'portfolio-range' || value === 'portfolio-date' || value === 'none') {
    return value;
  }
  return 'portfolio-date';
}

function bySortOrder(left: SubMenuItem, right: SubMenuItem): number {
  return (left.sortOrder ?? 0) - (right.sortOrder ?? 0);
}

function toReportMenuItem(menu: DynamicReportMenu): SubMenuItem {
  return {
    key: menu.menuCode || `report:${menu.reportCode}`,
    label: menu.menuName,
    path: menu.routePath,
    contextMode: normalizeContextMode(menu.contextMode),
    menuType: 'SQL_REPORT',
    permissionCode: menu.permissionCode,
    reportCode: menu.reportCode,
    dateMode: menu.dateMode,
    parentMenuKey: menu.parentMenuKey,
    sortOrder: menu.sortOrder ?? 0,
    filters: menu.filters ?? [],
  };
}

function cloneGroup(group: MainMenuGroup): MainMenuGroup {
  return {
    ...group,
    children: group.children.map((item) => ({ ...item })),
    sections: group.sections?.map((section) => ({
      ...section,
      children: section.children.map((item) => ({ ...item })),
    })),
  };
}

/**
 * 纯函数：将后端已发布 SQL 台账菜单按 groupKey / parentMenuKey / sortOrder
 * 合并到原生导航树，返回新树且绝不修改 MENU_REGISTRY。
 */
export function mergeUnifiedMenus(
  nativeGroups: readonly MainMenuGroup[],
  dynamicMenus: readonly DynamicReportMenu[],
): MainMenuGroup[] {
  const merged = nativeGroups.map(cloneGroup);
  const sortedMenus = [...(dynamicMenus ?? [])]
    .filter((menu) => menu && menu.reportCode && menu.routePath)
    .sort((left, right) => (left.sortOrder ?? 0) - (right.sortOrder ?? 0));
  for (const menu of sortedMenus) {
    const targetGroup = merged.find((group) =>
      group.menuGroupKey === menu.groupKey || group.key === menu.groupKey);
    if (!targetGroup) {
      continue;
    }
    const item = toReportMenuItem(menu);
    if (targetGroup.sections && targetGroup.sections.length > 0) {
      const section = targetGroup.sections.find((entry) => entry.key === menu.parentMenuKey);
      if (section) {
        section.children.push(item);
      }
    } else {
      targetGroup.children.push(item);
    }
  }
  for (const group of merged) {
    group.children.sort(bySortOrder);
    if (group.sections) {
      for (const section of group.sections) {
        section.children.sort(bySortOrder);
      }
      group.sections = group.sections.filter((section) => section.children.length > 0);
    }
  }
  return merged;
}

export function filterVisibleMenuGroups(
  groups: readonly MainMenuGroup[],
  isAdmin: boolean,
): MainMenuGroup[] {
  return [...groups]
    .filter((group) => !group.requiresAdmin || isAdmin)
    .sort((left, right) => left.order - right.order);
}

/** 在任意导航树中按路径反查菜单项（同时搜索扁平 children 与 sections 内子项）。 */
export function findMenuInGroups(
  groups: readonly MainMenuGroup[],
  path: string,
): MenuLookupResult | null {
  const target = normalizePath(path);
  for (const group of groups) {
    for (const item of group.children) {
      if (normalizePath(item.path) === target) {
        return { group, item };
      }
    }
    for (const section of group.sections ?? []) {
      for (const item of section.children) {
        if (normalizePath(item.path) === target) {
          return { group, item };
        }
      }
    }
  }
  return null;
}

/** 按 order 升序返回主菜单组，供导航渲染与路由生成共用。 */
export function getMenuGroups(): MainMenuGroup[] {
  return [...MENU_REGISTRY].sort((a, b) => a.order - b.order);
}

/** 按角色过滤可见主菜单组：requiresAdmin 分组仅 ADMIN 渲染。 */
export function getVisibleMenuGroups(isAdmin: boolean): MainMenuGroup[] {
  return filterVisibleMenuGroups(getMenuGroups(), isAdmin);
}

export function getDefaultHomePath(): string {
  for (const group of getMenuGroups()) {
    if (group.children.length > 0) {
      return group.children[0].path;
    }
  }
  throw new Error('MENU_REGISTRY must contain at least one sub-menu item');
}

export function findMenuByPath(path: string): MenuLookupResult | null {
  return findMenuInGroups(getMenuGroups(), path);
}
