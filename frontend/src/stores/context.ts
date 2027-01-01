import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { http } from '@/core/http';

/** 系统运行上下文（对齐 SystemContextDto）。 */
export interface SystemContextDto {
  platformDate: string;
  defaultDateRangeDays: number;
}

/** 组合主数据条目（对齐 PortfolioItemDto）。 */
export interface PortfolioItemDto {
  portId: string;
  portName: string;
  portRe: string | null;
  portType: string | null;
  ccy: string | null;
  managers: string | null;
  dealDept: string | null;
  vdate: string | null;
  mdate: string | null;
  parentPortId: string | null;
  portStat: string | null;
}

const MS_PER_DAY = 86400000;

/** 对 ISO 日期做确定性天数偏移，非法输入返回空串。 */
export function shiftIsoDate(isoDate: string, days: number): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (!match) {
    return '';
  }
  const utc = Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  return new Date(utc + days * MS_PER_DAY).toISOString().slice(0, 10);
}

export const useContextStore = defineStore('context', () => {
  const platformDate = ref('');
  const defaultDateRangeDays = ref(0);
  const portfolios = ref<PortfolioItemDto[]>([]);
  const selectedPortIds = ref<string[]>([]);
  const dateRange = ref<[string, string]>(['', '']);
  const refreshTick = ref(0);
  const initialized = ref(false);
  const loading = ref(false);

  /** 只读派生：兼容单产品/单日页面消费，严禁反向写入。 */
  const selectedPortId = computed<string>(() => selectedPortIds.value[0] ?? '');
  /** 只读派生：截止日优先取区间末日，回退平台日。 */
  const bizDate = computed<string>(() => dateRange.value[1] ?? platformDate.value);
  const selectedPortfolio = computed<PortfolioItemDto | null>(
    () => portfolios.value.find((item) => item.portId === selectedPortId.value) ?? null,
  );

  function setDefaultDates(): void {
    if (!platformDate.value) {
      return;
    }
    const days = Math.max(0, defaultDateRangeDays.value);
    dateRange.value = [shiftIsoDate(platformDate.value, -days), platformDate.value];
  }

  function reconcileSelectedPortIds(preferred: string[]): void {
    const validIds = new Set(portfolios.value.map((item) => item.portId));
    const kept = preferred.filter((id) => validIds.has(id));
    if (kept.length > 0) {
      selectedPortIds.value = kept;
      return;
    }
    const first = portfolios.value[0]?.portId;
    selectedPortIds.value = first ? [first] : [];
  }

  /** 进入主框架时调用一次，并发拉取平台日与授权组合列表。 */
  async function bootstrapContext(options: { resetDates?: boolean } = {}): Promise<void> {
    loading.value = true;
    try {
      const [systemContext, items] = await Promise.all([
        http.get<SystemContextDto>('/meta/system-context'),
        http.get<PortfolioItemDto[]>('/meta/portfolios'),
      ]);
      platformDate.value = systemContext.platformDate ?? '';
      defaultDateRangeDays.value = systemContext.defaultDateRangeDays ?? 0;
      portfolios.value = items ?? [];
      reconcileSelectedPortIds(selectedPortIds.value);
      if (options.resetDates || !dateRange.value[1]) {
        setDefaultDates();
      }
      initialized.value = true;
      refreshTick.value += 1;
    } finally {
      loading.value = false;
    }
  }

  /** 平台日修改：落库 → 更新平台日 → 重置默认区间 → 重拉组合并保留仍有效的已选组合。 */
  async function updatePlatformDate(date: string): Promise<SystemContextDto | null> {
    const updated = await http.put<SystemContextDto>('/meta/platform-date', { platformDate: date });
    platformDate.value = updated?.platformDate ?? date;
    if (typeof updated?.defaultDateRangeDays === 'number') {
      defaultDateRangeDays.value = updated.defaultDateRangeDays;
    }
    setDefaultDates();
    const items = await http.get<PortfolioItemDto[]>('/meta/portfolios');
    portfolios.value = items ?? [];
    reconcileSelectedPortIds(selectedPortIds.value);
    refreshTick.value += 1;
    return updated ?? null;
  }

  function setSelectedPortIds(portIds: string[]): void {
    selectedPortIds.value = [...portIds];
  }

  function setSelectedPortId(portId: string): void {
    selectedPortIds.value = portId ? [portId] : [];
  }

  function setBizDate(date: string): void {
    dateRange.value = [dateRange.value[0], date];
  }

  function setDateRange(range: [string, string]): void {
    dateRange.value = range;
  }

  function reset(): void {
    platformDate.value = '';
    defaultDateRangeDays.value = 0;
    portfolios.value = [];
    selectedPortIds.value = [];
    dateRange.value = ['', ''];
    refreshTick.value = 0;
    initialized.value = false;
  }

  return {
    platformDate,
    defaultDateRangeDays,
    portfolios,
    selectedPortIds,
    dateRange,
    refreshTick,
    initialized,
    loading,
    selectedPortId,
    bizDate,
    selectedPortfolio,
    bootstrapContext,
    updatePlatformDate,
    setSelectedPortIds,
    setSelectedPortId,
    setBizDate,
    setDateRange,
    reset,
  };
});
