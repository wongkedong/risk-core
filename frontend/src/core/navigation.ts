export type ContextMode = 'portfolio-date' | 'portfolio-range' | 'none';

export interface SubMenuItem {
  key: string;
  label: string;
  path: string;
  contextMode: ContextMode;
}

export interface MainMenuGroup {
  key: string;
  label: string;
  /** 组内业务域标题（抽屉二级说明，如「组合分析」「基础配置」）。 */
  subTitle: string;
  order: number;
  /** 置true的分组仅管理员可见（「系统管理」），路由 meta.requiresAdmin 同步生效。 */
  requiresAdmin: boolean;
  children: SubMenuItem[];
}

export interface MenuLookupResult {
  group: MainMenuGroup;
  item: SubMenuItem;
}

export const MENU_REGISTRY: readonly MainMenuGroup[] = [
  {
    key: 'invest',
    label: '投资分析',
    subTitle: '组合分析',
    order: 1,
    requiresAdmin: false,
    children: [
      {
        key: 'overview',
        label: '产品总览',
        path: '/portfolio/overview',
        contextMode: 'portfolio-range',
      },
      {
        key: 'holding',
        label: '持仓分析',
        path: '/portfolio/holding',
        contextMode: 'portfolio-range',
      },
      {
        key: 'trade',
        label: '交易分析',
        path: '/portfolio/trade',
        contextMode: 'portfolio-range',
      },
    ],
  },
  {
    key: 'system',
    label: '系统管理',
    subTitle: '基础配置',
    order: 2,
    requiresAdmin: true,
    children: [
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
    ],
  },
];

function normalizePath(path: string): string {
  return path.length > 1 ? path.replace(/\/+$/, '') : path;
}

/** 按 order 升序返回主菜单组，供导航渲染与路由生成共用。 */
export function getMenuGroups(): MainMenuGroup[] {
  return [...MENU_REGISTRY].sort((a, b) => a.order - b.order);
}

/** 按角色过滤可见主菜单组：requiresAdmin 分组仅 ADMIN 渲染。 */
export function getVisibleMenuGroups(isAdmin: boolean): MainMenuGroup[] {
  return getMenuGroups().filter((group) => !group.requiresAdmin || isAdmin);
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
  const target = normalizePath(path);
  for (const group of getMenuGroups()) {
    for (const item of group.children) {
      if (normalizePath(item.path) === target) {
        return { group, item };
      }
    }
  }
  return null;
}
