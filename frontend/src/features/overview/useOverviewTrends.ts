import { ref } from 'vue';
import type { PortfolioMetricTrendSeries } from '@/core/metricGrouping';
import { fetchOverviewTrends } from './api';

export interface OverviewTrendQuery {
  portIds: string[];
  startDate: string;
  endDate: string;
  tplId: number;
}

/** 产品总览趋势请求编排：切模板/视图或请求失败时清空旧序列，防止跨模板串数。 */
export function useOverviewTrends() {
  const dates = ref<string[]>([]);
  const series = ref<PortfolioMetricTrendSeries[]>([]);
  const trendLoading = ref(false);
  let trendSeq = 0;
  let lastTrendKey = '';

  function resetTrends(): void {
    trendSeq++;
    dates.value = [];
    series.value = [];
    lastTrendKey = '';
    trendLoading.value = false;
  }

  function isTrendFresh(key: string): boolean {
    return lastTrendKey !== '' && lastTrendKey === key;
  }

  async function loadTrends(
    hasTrends: boolean,
    query: OverviewTrendQuery | null,
    trendKey: string,
  ): Promise<void> {
    if (!hasTrends || !query) {
      resetTrends();
      return;
    }
    const seq = ++trendSeq;
    dates.value = [];
    series.value = [];
    lastTrendKey = '';
    trendLoading.value = true;
    try {
      const trend = await fetchOverviewTrends({
        portIds: query.portIds, startDate: query.startDate, endDate: query.endDate,
        templateId: query.tplId,
      });
      if (seq !== trendSeq) return;
      dates.value = trend?.dates ?? [];
      series.value = trend?.series ?? [];
      lastTrendKey = trendKey;
    } catch {
      if (seq === trendSeq) {
        dates.value = [];
        series.value = [];
      }
    } finally {
      if (seq === trendSeq) trendLoading.value = false;
    }
  }

  return { dates, series, trendLoading, resetTrends, isTrendFresh, loadTrends };
}
