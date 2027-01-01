<script setup lang="ts">
import { computed, ref } from 'vue';
import { useContextStore } from '@/stores/context';
import AssetAllocationTab from './AssetAllocationTab.vue';
import FullAssetTab from './FullAssetTab.vue';
import HoldingChangeTab from './HoldingChangeTab.vue';
import HoldingSeriesTab from './HoldingSeriesTab.vue';
import type { PenetrationMode } from './types';

type HoldingTab = 'allocation' | 'full-asset' | 'series' | 'change';

const TABS: { key: HoldingTab; label: string }[] = [
  { key: 'allocation', label: '资产配置' },
  { key: 'full-asset', label: '全量资产' },
  { key: 'series', label: '持仓时序' },
  { key: 'change', label: '持仓变动' },
];
const PENETRATION_OPTIONS: { label: string; value: PenetrationMode }[] = [
  { label: '穿透前', value: 'DIRECT' },
  { label: '仅自主穿透', value: 'SELF_ONLY' },
  { label: '仅委外穿透', value: 'OUTSOURCED_ONLY' },
  { label: '全穿透', value: 'FULL' },
];

const context = useContextStore();
const activeTab = ref<HoldingTab>('allocation');
const penetrationMode = ref<PenetrationMode>('DIRECT');

const contextLabel = computed(() => {
  const [start, end] = context.dateRange;
  return `组合 ${context.selectedPortIds.length} 个 · 区间 ${start || '--'} 至 ${end || '--'}`;
});
</script>

<template>
  <div class="holding-page">
    <div class="section-head">
      <div>
        <h2 class="section-title">
          持仓分析
        </h2>
        <div class="section-subinfo">
          {{ contextLabel }}
        </div>
      </div>
    </div>

    <div class="holding-toolbar">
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
      <div class="mode-switch">
        <span class="mode-label">穿透方式</span>
        <el-radio-group v-model="penetrationMode" size="small">
          <el-radio-button
            v-for="item in PENETRATION_OPTIONS"
            :key="item.value"
            :value="item.value"
          >
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <AssetAllocationTab
      v-if="activeTab === 'allocation'"
      :penetration-mode="penetrationMode"
      :refresh-tick="context.refreshTick"
    />
    <FullAssetTab
      v-else-if="activeTab === 'full-asset'"
      :port-ids="context.selectedPortIds"
      :date-range="context.dateRange"
      :penetration-mode="penetrationMode"
      :refresh-tick="context.refreshTick"
    />
    <HoldingSeriesTab
      v-else-if="activeTab === 'series'"
      :port-ids="context.selectedPortIds"
      :date-range="context.dateRange"
      :penetration-mode="penetrationMode"
      :refresh-tick="context.refreshTick"
    />
    <HoldingChangeTab
      v-else
      :port-ids="context.selectedPortIds"
      :date-range="context.dateRange"
      :penetration-mode="penetrationMode"
      :refresh-tick="context.refreshTick"
    />
  </div>
</template>

<style scoped>
.holding-page { display: flex; flex-direction: column; gap: 12px; }
.section-title { margin: 0 0 4px; font-size: 18px; font-weight: 600; color: var(--color-ink); }
.section-subinfo { font-size: 12px; color: var(--color-muted); }
.holding-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.card-tabs { display: flex; align-items: center; gap: 4px; }
.card-tab { position: relative; padding: 6px 14px; border: none; border-radius: 4px; background: transparent; color: var(--color-muted); font-size: 13px; font-weight: 500; cursor: pointer; }
.card-tab:hover { color: var(--color-ink); }
.card-tab.is-active { color: var(--color-primary); background: var(--color-primary-soft); font-weight: 600; }
.mode-switch { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.mode-label { font-size: 12px; color: var(--color-muted); }
</style>
