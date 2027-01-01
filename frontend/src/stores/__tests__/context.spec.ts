import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { shiftIsoDate, useContextStore } from '../context';

const { getMock } = vi.hoisted(() => ({ getMock: vi.fn() }));

vi.mock('@/core/http', () => ({
  http: { get: getMock },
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

describe('stores/context 初始化与默认日期计算', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    getMock.mockReset();
    mockMetaApis();
  });

  it('bootstrapContext 并发拉取 platformDate 与组合并计算默认日期', async () => {
    const context = useContextStore();
    await context.bootstrapContext();

    expect(getMock).toHaveBeenCalledTimes(2);
    expect(getMock).toHaveBeenCalledWith('/meta/system-context');
    expect(getMock).toHaveBeenCalledWith('/meta/portfolios');
    expect(context.platformDate).toBe('2026-03-31');
    expect(context.defaultDateRangeDays).toBe(90);
    expect(context.bizDate).toBe('2026-03-31');
    expect(context.dateRange).toEqual(['2025-12-31', '2026-03-31']);
    expect(context.selectedPortId).toBe('P001');
    expect(context.selectedPortfolio?.portName).toBe('稳健增长组合');
    expect(context.initialized).toBe(true);
  });

  it('shiftIsoDate 正确处理跨月与跨年边界', () => {
    expect(shiftIsoDate('2026-03-01', -1)).toBe('2026-02-28');
    expect(shiftIsoDate('2026-01-01', -90)).toBe('2025-10-03');
    expect(shiftIsoDate('invalid', -1)).toBe('');
  });

  it('再次刷新且 resetDates=false 时保留用户已选日期', async () => {
    const context = useContextStore();
    await context.bootstrapContext();
    context.setBizDate('2026-02-15');
    context.setDateRange(['2026-01-01', '2026-02-15']);
    await context.bootstrapContext({ resetDates: false });

    expect(context.bizDate).toBe('2026-02-15');
    expect(context.dateRange).toEqual(['2026-01-01', '2026-02-15']);
    expect(context.selectedPortId).toBe('P001');
  });
});
