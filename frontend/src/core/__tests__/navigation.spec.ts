import { afterEach, describe, expect, it } from 'vitest';
import {
  MENU_REGISTRY,
  findMenuByPath,
  getDefaultHomePath,
  getMenuGroups,
  getVisibleMenuGroups,
  type MainMenuGroup,
} from '../navigation';

const originalGroups = [...MENU_REGISTRY];

afterEach(() => {
  const registry = MENU_REGISTRY as MainMenuGroup[];
  registry.splice(0, registry.length, ...originalGroups);
});

describe('core/navigation 声明式导航注册表', () => {
  it('MENU_REGISTRY 按 order 升序包含「投资分析」与「系统管理」两个分组', () => {
    expect(MENU_REGISTRY.length).toBe(2);
    expect(MENU_REGISTRY.map((group) => group.order)).toEqual([1, 2]);

    const invest = MENU_REGISTRY[0];
    expect(invest.key).toBe('invest');
    expect(invest.label).toBe('投资分析');
    expect(invest.subTitle).toBe('组合分析');
    expect(invest.requiresAdmin).toBe(false);
    expect(invest.children.map((item) => item.label)).toEqual([
      '产品总览', '持仓分析', '交易分析',
    ]);

    const system = MENU_REGISTRY[1];
    expect(system.key).toBe('system');
    expect(system.label).toBe('系统管理');
    expect(system.subTitle).toBe('基础配置');
    expect(system.requiresAdmin).toBe(true);
    expect(system.children.map((item) => item.label)).toEqual([
      '指标库管理', '系统模板管理', '数据字典管理', '台账报表管理', '用户与组合授权', '操作审计日志',
    ]);
    expect(system.children.map((item) => item.contextMode)).toEqual([
      'none', 'none', 'none', 'none', 'none', 'none',
    ]);
    expect(system.sections?.map((section) => section.label)).toEqual([
      '基础配置', '权限与审计',
    ]);
    expect(system.sections?.map((section) => section.children.map((item) => item.label))).toEqual([
      ['指标库管理', '系统模板管理', '数据字典管理', '台账报表管理'],
      ['用户与组合授权', '操作审计日志'],
    ]);
  });

  it('权限与审计路由可反查并受管理员分组守卫', () => {
    const userMenu = findMenuByPath('/admin/users');
    const auditMenu = findMenuByPath('/admin/audit-logs');
    expect(userMenu?.item.label).toBe('用户与组合授权');
    expect(auditMenu?.item.label).toBe('操作审计日志');
    expect(userMenu?.group.requiresAdmin).toBe(true);
    expect(auditMenu?.group.requiresAdmin).toBe(true);
    expect(getVisibleMenuGroups(false).flatMap((group) => group.children)
      .map((item) => item.path)).not.toContain('/admin/users');
  });

  it('getVisibleMenuGroups 对普通用户隐藏「系统管理」，管理员全量可见', () => {
    expect(getVisibleMenuGroups(false).map((group) => group.key)).toEqual(['invest']);
    expect(getVisibleMenuGroups(true).map((group) => group.key)).toEqual(['invest', 'system']);
  });

  it('T2B-1-1: getDefaultHomePath 返回默认首页', () => {
    expect(getDefaultHomePath()).toBe('/portfolio/overview');
  });

  it('getMenuGroups 按 order 升序返回主菜单组且不修改注册表', () => {
    const registry = MENU_REGISTRY as MainMenuGroup[];
    registry.push({
      key: 'later-group',
      label: '后置组',
      subTitle: '',
      order: 9,
      requiresAdmin: false,
      children: [],
    });
    expect(getMenuGroups().map((group) => group.order)).toEqual([1, 2, 9]);
    expect(MENU_REGISTRY.map((group) => group.order)).toEqual([1, 2, 9]);
  });

  it('按 order 排序后取首个非空主菜单组的首个子菜单', () => {
    const registry = MENU_REGISTRY as MainMenuGroup[];
    registry.push({
      key: 'empty-group',
      label: '空组',
      subTitle: '',
      order: 0,
      requiresAdmin: false,
      children: [],
    });
    registry.push({
      key: 'front-group',
      label: '前置组',
      subTitle: '',
      order: -1,
      requiresAdmin: false,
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
