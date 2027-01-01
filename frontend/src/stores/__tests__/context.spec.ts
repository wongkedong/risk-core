import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { shiftIsoDate, useContextStore } from '../context';

const { getMock, putMock } = vi.hoisted(() => ({
  getMock: vi.fn(),
  putMock: vi.fn(),
}));

vi.mock('@/core/http', () => ({
  http: { get: getMock, put: putMock },
}));

const SYSTEM_CONTEXT = {
  platformDate: '2026-03-31',
  defaultDateRangeDays: 90,
};

const PORTFOLIOS = [
  {
    portId: 'P001',
    portName: '稳健增长组合',
    portRe: 'RE001',
    portType: '公募',
    ccy: 'CNY',
    managers: '张三',
    dealDept: '投资部',
    vdate: '2020-01-01',
    mdate: '2026-03-31',
    parentPortId: null,
    portStat: '1',
  },
  {
    portId: 'P002',
    portName: '多资产配置组合',
    portRe: 'RE002',
    portType: '专户',
    ccy: 'CNY',
    managers: '李四',
    dealDept: '投资部',
    vdate: '2021-01-01',
    mdate: '2026-03-31',
    parentPortId: null,
    portStat: '1',
  },
];

function mockMetaApis(): void {
  getMock.mockImplementation((url: string) => {
    if (url === '/meta/system-context') {
      return Promise.resolve(SYSTEM_CONTEXT);
    }
    if (url === '/meta/portfolios') {
      return Promise.resolve(PORTFOLIOS);
    }
    return Promise.reject(new Error(`Unexpected URL: ${url}`));
  });
}

describe('stores/context 多选上下文与平台日更新', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    getMock.mockReset();
    putMock.mockReset();
    mockMetaApis();
  });

  it('T3A-3-1 bootstrapContext 默认选中首个授权组合并计算区间', async () => {
    const context = useContextStore();
    await context.bootstrapContext();

    expect(getMock).toHaveBeenCalledTimes(2);
    expect(getMock).toHaveBeenCalledWith('/meta/system-context');
    expect(getMock).toHaveBeenCalledWith('/meta/portfolios');
    expect(context.platformDate).toBe('2026-03-31');
    expect(context.defaultDateRangeDays).toBe(90);
    expect(context.selectedPortIds).toEqual(['P001']);
    expect(context.selectedPortId).toBe('P001');
    expect(context.bizDate).toBe('2026-03-31');
    expect(context.dateRange).toEqual(['2025-12-31', '2026-03-31']);
    expect(context.selectedPortfolio?.portName).toBe('稳健增长组合');
    expect(context.refreshTick).toBe(1);
    expect(context.initialized).toBe(true);
  });

  it('shiftIsoDate 正确处理跨月与跨年边界', () => {
    expect(shiftIsoDate('2026-03-01', -1)).toBe('2026-02-28');
    expect(shiftIsoDate('2026-01-01', -90)).toBe('2025-10-03');
    expect(shiftIsoDate('invalid', -1)).toBe('');
  });

  it('重新拉取且 resetDates=false 时保留已选组合与日期区间', async () => {
    const context = useContextStore();
    await context.bootstrapContext();
    context.setSelectedPortIds(['P001', 'P002']);
    context.setDateRange(['2026-01-01', '2026-02-15']);
    await context.bootstrapContext({ resetDates: false });

    expect(context.selectedPortIds).toEqual(['P001', 'P002']);
    expect(context.bizDate).toBe('2026-02-15');
    expect(context.dateRange).toEqual(['2026-01-01', '2026-02-15']);
    expect(context.selectedPortId).toBe('P001');
  });

  it('T3A-3-1 updatePlatformDate 落库并按新平台日重置区间并保留有效组合', async () => {
    const context = useContextStore();
    await context.bootstrapContext();
    context.setSelectedPortIds(['P001', 'P002']);
    putMock.mockResolvedValue({ platformDate: '2026-06-30', defaultDateRangeDays: 90 });
    getMock.mockImplementation((url: string) => {
      if (url === '/meta/portfolios') {
        return Promise.resolve([PORTFOLIOS[1], { ...PORTFOLIOS[1], portId: 'P003', portName: '新组合' }]);
      }
      return Promise.reject(new Error(`Unexpected URL: ${url}`));
    });

    await context.updatePlatformDate('2026-06-30');

    expect(putMock).toHaveBeenCalledWith('/meta/platform-date', { platformDate: '2026-06-30' });
    expect(context.platformDate).toBe('2026-06-30');
    expect(context.dateRange).toEqual(['2026-04-01', '2026-06-30']);
    expect(context.selectedPortIds).toEqual(['P002']);
    expect(context.refreshTick).toBe(2);
  });

  it('updatePlatformDate 已选组合全部失效时回退首个组合', async () => {
    const context = useContextStore();
    await context.bootstrapContext();
    context.setSelectedPortIds(['P001', 'P002']);
    putMock.mockResolvedValue({ platformDate: '2026-07-01', defaultDateRangeDays: 30 });
    getMock.mockImplementation((url: string) => {
      if (url === '/meta/portfolios') {
        return Promise.resolve([{ ...PORTFOLIOS[0], portId: 'P009', portName: '全新组合' }]);
      }
      return Promise.reject(new Error(`Unexpected URL: ${url}`));
    });

    await context.updatePlatformDate('2026-07-01');

    expect(context.dateRange).toEqual(['2026-06-01', '2026-07-01']);
    expect(context.selectedPortIds).toEqual(['P009']);
  });
});
