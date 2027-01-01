import { afterEach, describe, expect, it } from 'vitest';
import {
  MENU_REGISTRY,
  findMenuByPath,
  getDefaultHomePath,
  getMenuGroups,
  type MainMenuGroup,
} from '../navigation';

const originalGroups = [...MENU_REGISTRY];

afterEach(() => {
  const registry = MENU_REGISTRY as MainMenuGroup[];
  registry.splice(0, registry.length, ...originalGroups);
});

describe('core/navigation 声明式导航注册表', () => {
  it('MENU_REGISTRY 按 order 升序且仅包含已上线主菜单', () => {
    expect(MENU_REGISTRY.length).toBe(1);
    expect(MENU_REGISTRY[0].key).toBe('portfolio');
    expect(MENU_REGISTRY[0].label).toBe('组合分析');
    expect(MENU_REGISTRY[0].order).toBe(1);
    expect(MENU_REGISTRY.map((group) => group.order)).toEqual([1]);
    expect(MENU_REGISTRY[0].children).toEqual([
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
    ]);
  });

  it('T2B-1-1: getDefaultHomePath 返回默认首页', () => {
    expect(getDefaultHomePath()).toBe('/portfolio/overview');
  });

  it('getMenuGroups 按 order 升序返回主菜单组且不修改注册表', () => {
    const registry = MENU_REGISTRY as MainMenuGroup[];
    registry.push({
      key: 'later-group',
      label: '后置组',
      order: 9,
      children: [],
    });
    expect(getMenuGroups().map((group) => group.order)).toEqual([1, 9]);
    expect(MENU_REGISTRY.map((group) => group.order)).toEqual([1, 9]);
  });

  it('按 order 排序后取首个非空主菜单组的首个子菜单', () => {
    const registry = MENU_REGISTRY as MainMenuGroup[];
    registry.push({
      key: 'empty-group',
      label: '空组',
      order: 0,
      children: [],
    });
    registry.push({
      key: 'front-group',
      label: '前置组',
      order: -1,
      children: [
        {
          key: 'front-item',
          label: '前置页',
          path: '/front/item',
          contextMode: 'none',
        },
      ],
    });
    expect(getDefaultHomePath()).toBe('/front/item');
  });

  it('注册表为空时 getDefaultHomePath 抛出明确错误', () => {
    const registry = MENU_REGISTRY as MainMenuGroup[];
    registry.splice(0, registry.length);
    expect(() => getDefaultHomePath()).toThrow(
      'MENU_REGISTRY must contain at least one sub-menu item',
    );
  });

  it('T2B-1-2: findMenuByPath 精确匹配并规范化尾部斜杠', () => {
    const expected = {
      group: MENU_REGISTRY[0],
      item: MENU_REGISTRY[0].children[1],
    };
    expect(findMenuByPath('/portfolio/holding')).toEqual(expected);
    expect(findMenuByPath('/portfolio/holding/')).toEqual(expected);
    expect(findMenuByPath('/portfolio/holding///')).toEqual(expected);
  });

  it('所有注册子菜单均可反查到所属主菜单', () => {
    for (const group of MENU_REGISTRY) {
      for (const item of group.children) {
        expect(findMenuByPath(item.path)).toEqual({ group, item });
      }
    }
  });

  it('T2B-1-3: 未知路径与旧扁平路径返回 null', () => {
    expect(findMenuByPath('/unknown')).toBeNull();
    expect(findMenuByPath('/')).toBeNull();
    expect(findMenuByPath('')).toBeNull();
    expect(findMenuByPath('/overview')).toBeNull();
    expect(findMenuByPath('/portfolio/unknown')).toBeNull();
  });
});
