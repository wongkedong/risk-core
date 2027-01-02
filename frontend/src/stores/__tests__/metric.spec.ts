import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { useMetricStore, type ModuleMetricBucket } from '../metric';

const { getMock, postMock } = vi.hoisted(() => ({
  getMock: vi.fn(),
  postMock: vi.fn(),
}));

vi.mock('@/core/http', () => ({
  http: { get: getMock, post: postMock },
}));

const CATALOG = [
  { metricCode: 'nav', metricName: '单位净值', categoryCode: 'C1', categoryName: '净值',
    sourceGroup: 'G', formatType: 'NAV', decimalPlaces: 4, unit: '', trendCapable: 1,
    description: '', sortOrder: 1 },
];
const TEMPLATES = [
  { id: 1, moduleKey: 'overview', templateName: '系统默认', scope: 'SYSTEM', ownerUserId: null,
    isDefault: true, metricCodes: ['nav'], trendMetricCodes: ['nav'] },
];

function bucketState(store: ReturnType<typeof useMetricStore>, moduleKey: string): ModuleMetricBucket {
  return store.getBucket(moduleKey);
}

describe('stores/metric 指标缓存失效', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    getMock.mockReset();
    postMock.mockReset();
  });

  it('loadModule 首次拉取后命中缓存，loaded=false 后重新拉取', async () => {
    getMock
      .mockResolvedValueOnce(CATALOG)
      .mockResolvedValueOnce(TEMPLATES)
      .mockResolvedValueOnce(CATALOG)
      .mockResolvedValueOnce(TEMPLATES);
    const store = useMetricStore();

    await store.ensureLoaded('overview');
    await store.ensureLoaded('overview');
    expect(getMock).toHaveBeenCalledTimes(2);

    store.invalidateModule('overview');
    expect(bucketState(store, 'overview').loaded).toBe(false);
    await store.ensureLoaded('overview');
    expect(getMock).toHaveBeenCalledTimes(4);
  });

  it('invalidateModule 仅失效目标模块', async () => {
    getMock.mockImplementation((url: string) =>
      url.includes('/templates') ? Promise.resolve(TEMPLATES) : Promise.resolve(CATALOG));
    const store = useMetricStore();

    await store.ensureLoaded('overview');
    await store.ensureLoaded('trade');
    expect(bucketState(store, 'overview').loaded).toBe(true);
    expect(bucketState(store, 'trade').loaded).toBe(true);

    store.invalidateModule('trade');
    expect(bucketState(store, 'trade').loaded).toBe(false);
    expect(bucketState(store, 'overview').loaded).toBe(true);
  });

  it('invalidateAll 失效全部模块缓存', async () => {
    getMock.mockImplementation((url: string) =>
      url.includes('/templates') ? Promise.resolve(TEMPLATES) : Promise.resolve(CATALOG));
    const store = useMetricStore();

    await store.ensureLoaded('overview');
    await store.ensureLoaded('holding');
    store.invalidateAll();
    expect(bucketState(store, 'overview').loaded).toBe(false);
    expect(bucketState(store, 'holding').loaded).toBe(false);
  });

  it('invalidateModule 对未加载模块安全无副作用', () => {
    const store = useMetricStore();
    store.invalidateModule('unknown');
    expect(bucketState(store, 'unknown').loaded).toBe(false);
  });
});
