<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import * as echarts from 'echarts';
import type { ECharts } from 'echarts';
import MetricCard from '@/components/MetricCard.vue';
import { formatMoney, formatNav, formatRatio, formatText } from '@/core/format';
import { shiftIsoDate, useContextStore } from '@/stores/context';
import { fetchNavSeries, fetchOverviewSummary } from './api';
import { buildNavChartOption } from './navChartOption';
import type { NavPointDto, OverviewSummaryDto } from './types';

type RangeMode = '1M' | '3M' | '1Y' | 'custom';
const RANGE_DAYS: Record<Exclude<RangeMode, 'custom'>, number> = {
  '1M': 30,
  '3M': 90,
  '1Y': 365,
};
const RANGE_OPTIONS: RangeMode[] = ['1M', '3M', '1Y', 'custom'];

const context = useContextStore();
const summary = ref<OverviewSummaryDto | null>(null);
const navPoints = ref<NavPointDto[]>([]);
const loading = ref(false);
const chartLoading = ref(false);
const rangeMode = ref<RangeMode>('3M');
const customRange = ref<[string, string]>(['', '']);
const chartEl = ref<HTMLDivElement | null>(null);
let chart: ECharts | null = null;

const activeRange = computed<[string, string]>(() => {
  if (rangeMode.value === 'custom') {
    return customRange.value;
  }
  const end = context.bizDate;
  return [shiftIsoDate(end, -RANGE_DAYS[rangeMode.value]), end];
});

const metrics = computed(() => {
  const item = summary.value;
  return [
    { label: '单位净值', value: formatNav(item?.nav), hint: '' },
    { label: '累计净值', value: formatNav(item?.ljNav), hint: '' },
    { label: '资产净值', value: formatMoney(item?.netAsset), hint: formatText(item?.ccy) },
    { label: '资产总值', value: formatMoney(item?.totalAsset), hint: formatText(item?.ccy) },
    { label: '总负债', value: formatMoney(item?.totalLiability), hint: formatText(item?.ccy) },
    { label: '总份额', value: formatMoney(item?.shares), hint: '' },
    { label: '杠杆率', value: formatRatio(item?.leverRatio), hint: '' },
    { label: '币种', value: formatText(item?.ccy), hint: '' },
  ];
});

async function loadSummary(): Promise<void> {
  const { selectedPortId: portId, bizDate } = context;
  if (!portId || !bizDate) {
    summary.value = null;
    return;
  }
  loading.value = true;
  try {
    summary.value = await fetchOverviewSummary(portId, bizDate);
  } finally {
    loading.value = false;
  }
}

async function loadNavSeries(): Promise<void> {
  const [startDate, endDate] = activeRange.value;
  const portId = context.selectedPortId;
  if (!portId || !startDate || !endDate) {
    navPoints.value = [];
    return;
  }
  chartLoading.value = true;
  try {
    navPoints.value = await fetchNavSeries(portId, startDate, endDate);
  } finally {
    chartLoading.value = false;
  }
}

function applyChartOption(): void {
  chart?.setOption(buildNavChartOption(navPoints.value), true);
}

function handleResize(): void {
  chart?.resize();
}

function setRangeMode(mode: RangeMode): void {
  rangeMode.value = mode;
  if (mode === 'custom' && (!customRange.value[0] || !customRange.value[1])) {
    const end = context.bizDate || '';
    customRange.value = [shiftIsoDate(end, -180), end];
  }
  void loadNavSeries();
}

function onCustomRangeChange(value: unknown): void {
  if (
    Array.isArray(value)
    && value.length === 2
    && typeof value[0] === 'string'
    && typeof value[1] === 'string'
  ) {
    customRange.value = [value[0], value[1]];
    void loadNavSeries();
  }
}

watch([() => context.selectedPortId, () => context.bizDate], () => {
  void loadSummary();
  void loadNavSeries();
}, { immediate: true });

watch(navPoints, () => {
  void nextTick(applyChartOption);
});

onMounted(() => {
  if (chartEl.value) {
    chart = echarts.init(chartEl.value);
    applyChartOption();
  }
  window.addEventListener('resize', handleResize);
});

onUnmounted(() => {
  window.removeEventListener('resize', handleResize);
  chart?.dispose();
  chart = null;
});
</script>

<template>
  <div class="overview-page">
    <div class="section-head">
      <div>
        <h2 class="section-title">
          产品总览
        </h2>
        <div class="section-subtab">
          组合 {{ context.selectedPortId || '--' }} · 业务日 {{ context.bizDate || '--' }}
        </div>
      </div>
      <div class="range-controls">
        <el-button
          v-for="mode in RANGE_OPTIONS"
          :key="mode"
          size="small"
          :type="rangeMode === mode ? 'primary' : 'default'"
          @click="setRangeMode(mode)"
        >
          {{ mode === 'custom' ? '自定义' : `近${mode}` }}
        </el-button>
        <el-date-picker
          v-if="rangeMode === 'custom'"
          :model-value="customRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          size="small"
          class="custom-range"
          @update:model-value="onCustomRangeChange"
        />
      </div>
    </div>

    <div
      v-loading="loading"
      class="metrics-grid"
    >
      <MetricCard
        v-for="metric in metrics"
        :key="metric.label"
        :label="metric.label"
        :value="metric.value"
        :hint="metric.hint"
      />
    </div>
    <div
      v-if="!summary && !loading"
      class="empty-hint"
    >
      当日暂无估值汇总数据
    </div>

    <div class="chart-card">
      <div class="chart-title">
        净值走势
      </div>
      <div class="chart-wrap">
        <div
          ref="chartEl"
          v-loading="chartLoading"
          class="nav-chart"
        />
        <div
          v-if="navPoints.length === 0 && !chartLoading"
          class="chart-empty"
        >
          区间内暂无净值数据
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.overview-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.section-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.section-title {
  margin: 0 0 4px;
  font-size: 18px;
  font-weight: 600;
  color: var(--color-ink);
}

.section-subinfo {
  font-size: 12px;
  color: var(--color-muted);
}

.range-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.custom-range {
  width: 240px;
}

.metrics-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.empty-hint {
  margin-top: -6px;
  font-size: 12px;
  color: var(--color-muted);
}

.chart-card {
  padding: 16px 18px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.chart-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-ink);
  margin-bottom: 12px;
}

.chart-wrap {
  position: relative;
}

.nav-chart {
  width: 100%;
  height: 320px;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: var(--color-muted);
  pointer-events: none;
}

@media (max-width: 960px) {
  .metrics-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
