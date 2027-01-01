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
  order: number;
  children: SubMenuItem[];
}

export interface MenuLookupResult {
  group: MainMenuGroup;
  item: SubMenuItem;
}

export const MENU_REGISTRY: readonly MainMenuGroup[] = [
  {
    key: 'portfolio',
    label: '组合分析',
    order: 1,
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
];

function normalizePath(path: string): string {
  return path.length > 1 ? path.replace(/\/+$/, '') : path;
}

/** 按 order 升序返回主菜单组，供导航渲染与路由生成共用。 */
export function getMenuGroups(): MainMenuGroup[] {
  return [...MENU_REGISTRY].sort((a, b) => a.order - b.order);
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
