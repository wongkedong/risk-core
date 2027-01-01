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
  const selectedPortId = ref('');
  const bizDate = ref('');
  const dateRange = ref<[string, string]>(['', '']);
  const initialized = ref(false);
  const loading = ref(false);

  const selectedPortfolio = computed<PortfolioItemDto | null>(
    () => portfolios.value.find((item) => item.portId === selectedPortId.value) ?? null,
  );

  function setDefaultDates(): void {
    if (!platformDate.value) {
      return;
    }
    bizDate.value = platformDate.value;
    const days = Math.max(0, defaultDateRangeDays.value);
    dateRange.value = [shiftIsoDate(platformDate.value, -days), platformDate.value];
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
      if (!selectedPortId.value && portfolios.value.length > 0) {
        selectedPortId.value = portfolios.value[0].portId;
      }
      if (options.resetDates || !bizDate.value) {
        setDefaultDates();
      }
      initialized.value = true;
    } finally {
      loading.value = false;
    }
  }

  function setSelectedPortId(portId: string): void {
    selectedPortId.value = portId;
  }

  function setBizDate(date: string): void {
    bizDate.value = date;
  }

  function setDateRange(range: [string, string]): void {
    dateRange.value = range;
  }

  function reset(): void {
    platformDate.value = '';
    defaultDateRangeDays.value = 0;
    portfolios.value = [];
    selectedPortId.value = '';
    bizDate.value = '';
    dateRange.value = ['', ''];
    initialized.value = false;
  }

  return {
    platformDate,
    defaultDateRangeDays,
    portfolios,
    selectedPortId,
    bizDate,
    dateRange,
    initialized,
    loading,
    selectedPortfolio,
    bootstrapContext,
    setSelectedPortId,
    setBizDate,
    setDateRange,
    reset,
  };
});
