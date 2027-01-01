<script setup lang="ts">
import { computed, ref } from 'vue';
import { useContextStore } from '@/stores/context';
import AssetTradeTab from './AssetTradeTab.vue';
import TradeSummaryTab from './TradeSummaryTab.vue';

type TradeTab = 'summary' | 'asset-trade';

const TABS: { key: TradeTab; label: string }[] = [
  { key: 'summary', label: '交易统计' },
  { key: 'asset-trade', label: '资产交易明细' },
];

const context = useContextStore();
const activeTab = ref<TradeTab>('summary');

const contextLabel = computed(() => {
  const [start, end] = context.dateRange;
  return `组合 ${context.selectedPortIds.length} 个 · 区间 ${start || '--'} 至 ${end || '--'}`;
});
</script>

<template>
  <div class="trade-page">
    <div class="section-head">
      <div>
        <h2 class="section-title">
          交易分析
        </h2>
        <div class="section-subinfo">
          {{ contextLabel }}
        </div>
      </div>
    </div>

    <div class="trade-toolbar">
      <div class="card-tabs" role="tablist">
        <button
          v-for="tab in TABS"
          :key="tab.key"
          type="button"
          role="tab"
          class="card-tab"
          :class="{ 'is-active': activeTab === tab.key }"
          :aria-selected="activeTab === tab.key"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <TradeSummaryTab
      v-if="activeTab === 'summary'"
      :port-ids="context.selectedPortIds"
      :date-range="context.dateRange"
      :refresh-tick="context.refreshTick"
    />
    <AssetTradeTab
      v-else
      :port-ids="context.selectedPortIds"
      :date-range="context.dateRange"
      :refresh-tick="context.refreshTick"
    />
  </div>
</template>

<style scoped>
.trade-page { display: flex; flex-direction: column; gap: 12px; }
.section-title { margin: 0 0 4px; font-size: 18px; font-weight: 600; color: var(--color-ink); }
.section-subinfo { font-size: 12px; color: var(--color-muted); }
.trade-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.card-tabs { display: flex; align-items: center; gap: 4px; }
.card-tab { position: relative; padding: 6px 14px; border: none; border-radius: 4px; background: transparent; color: var(--color-muted); font-size: 13px; font-weight: 500; cursor: pointer; }
.card-tab:hover { color: var(--color-ink); }
.card-tab.is-active { color: var(--color-primary); background: var(--color-primary-soft); font-weight: 600; }
</style>
