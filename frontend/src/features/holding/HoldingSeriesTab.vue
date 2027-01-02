<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import * as echarts from 'echarts';
import type { ECharts } from 'echarts';
import { formatMetricValue, type NumericInput } from '@/core/format';
import { fetchHoldingSeries } from './api';
import { useCategoryDict } from './categoryDict';
import {
  buildHoldingSeriesOption,
  type HoldingSeriesChartType,
  type HoldingSeriesValueMode,
} from './holdingSeriesChartOption';
import type { AllocationDimension, HoldingSeriesDto, PenetrationMode } from './types';

interface SummaryRow {
  category: string;
  mv: NumericInput;
  ratio: NumericInput;
}

const DIMENSION_OPTIONS: { label: string; value: AllocationDimension }[] = [
  { label: '金融产品大类', value: 'SEC_TYPE' },
  { label: '金融产品二级分类', value: 'SEC_TYPE2' },
  { label: '申万一级行业', value: 'INDUSTRY_SW' },
  { label: '会计分类', value: 'ACCOUNT_CLASS_TYPE' },
  { label: '币种', value: 'CURRENCY' },
];

const props = defineProps<{
  portIds: string[];
  dateRange: [string, string];
  penetrationMode: PenetrationMode;
  refreshTick: number;
}>();

const dimension = ref<AllocationDimension>('SEC_TYPE');
const valueMode = ref<HoldingSeriesValueMode>('mv');
const chartType = ref<HoldingSeriesChartType>('area');
const seriesData = ref<HoldingSeriesDto | null>(null);
const loading = ref(false);
const chartEl = ref<HTMLDivElement | null>(null);
const { dictStore, displayCategory, chartLabelFor } = useCategoryDict(dimension);
let chart: ECharts | null = null;
let requestSeq = 0;

const endDate = computed(() => props.dateRange[1] || '--');

const endSummary = computed<SummaryRow[]>(() => {
  const data = seriesData.value;
  if (!data || data.dates.length === 0 || data.series.length === 0) return [];
  const lastIndex = data.dates.length - 1;
  return data.series.map((item) => ({
    category: item.category,
    mv: item.mvValues?.[lastIndex] ?? null,
    ratio: item.ratioValues?.[lastIndex] ?? null,
  }));
});

const endTotalMv = computed<NumericInput>(() => {
  const data = seriesData.value;
  if (!data || data.dates.length === 0 || !data.totalMvValues) return null;
  return data.totalMvValues[data.dates.length - 1] ?? null;
});

function formatMv(value: NumericInput): string {
  return formatMetricValue(value, null, 'AMOUNT', 2);
}

function formatRatioText(value: NumericInput): string {
  return formatMetricValue(value, null, 'PERCENT', 2);
}

async function loadSeries(): Promise<void> {
  const [startDate, endDateValue] = props.dateRange;
  const seq = ++requestSeq;
  if (props.portIds.length === 0 || !startDate || !endDateValue) {
    seriesData.value = null;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const data = await fetchHoldingSeries({
      portIds: [...props.portIds],
      startDate,
      endDate: endDateValue,
      penetrationMode: props.penetrationMode,
      dimension: dimension.value,
    });
    if (seq !== requestSeq) return;
    seriesData.value = data;
  } catch {
    if (seq === requestSeq) seriesData.value = null;
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

function renderChart(): void {
  if (!chartEl.value) return;
  if (!chart) {
    chart = echarts.init(chartEl.value);
  }
  const data = seriesData.value;
  if (!data || data.dates.length === 0 || data.series.length === 0) {
    chart.clear();
    return;
  }
  chart.setOption(
    buildHoldingSeriesOption(data, valueMode.value, chartType.value, chartLabelFor() ?? undefined),
    true,
  );
}

function handleResize(): void {
  chart?.resize();
}

watch(
  [() => props.portIds.join(','), () => props.dateRange.join(','), () => props.penetrationMode,
    dimension, () => props.refreshTick],
  () => {
    void loadSeries();
  },
  { immediate: true },
);

watch(
  [seriesData, valueMode, chartType, () => dictStore.index],
  () => {
    void nextTick(renderChart);
  },
  { deep: true },
);

onMounted(() => {
  window.addEventListener('resize', handleResize);
  void nextTick(renderChart);
});

onUnmounted(() => {
  window.removeEventListener('resize', handleResize);
  if (chart) {
    chart.dispose();
    chart = null;
  }
});
</script>

<template>
  <div class="series-tab">
    <div class="tab-toolbar">
      <div class="toolbar-left">
        <el-select v-model="dimension" size="small" class="dimension-select">
          <el-option v-for="item in DIMENSION_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-radio-group v-model="valueMode" size="small">
          <el-radio-button value="mv">全价市值</el-radio-button>
          <el-radio-button value="ratio">市值占比</el-radio-button>
        </el-radio-group>
        <el-radio-group v-model="chartType" size="small">
          <el-radio-button value="area">堆叠面积</el-radio-button>
          <el-radio-button value="line">折线图</el-radio-button>
        </el-radio-group>
      </div>
      <span class="range-hint">区间 {{ dateRange[0] || '--' }} 至 {{ dateRange[1] || '--' }}</span>
    </div>

    <div class="chart-panel">
      <div v-loading="loading" class="chart-body">
        <div ref="chartEl" class="series-chart" />
        <div v-if="!loading && endSummary.length === 0" class="chart-empty">暂无持仓时序数据</div>
      </div>
    </div>

    <div class="summary-panel">
      <div class="panel-head">
        <span class="panel-title">期末分类概览</span>
        <span class="summary-total">期末日 {{ endDate }} · 总全价市值 {{ formatMv(endTotalMv) }}</span>
      </div>
      <el-table :data="endSummary" border stripe size="small" empty-text="暂无持仓时序数据" row-key="category">
        <el-table-column label="分类" min-width="160">
          <template #default="{ row }">{{ displayCategory(row.category) }}</template>
        </el-table-column>
        <el-table-column label="期末全价市值" align="right" min-width="160">
          <template #default="{ row }">{{ formatMv(row.mv) }}</template>
        </el-table-column>
        <el-table-column label="期末市值占比" align="right" min-width="140">
          <template #default="{ row }">{{ formatRatioText(row.ratio) }}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.series-tab { display: flex; flex-direction: column; gap: 12px; }
.tab-toolbar, .chart-panel, .summary-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.tab-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
.toolbar-left { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.dimension-select { width: 170px; }
.range-hint, .summary-total { font-size: 12px; color: var(--color-muted); }
.chart-body { position: relative; }
.series-chart { width: 100%; height: 360px; }
.chart-empty { position: absolute; inset: 12px; display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--color-muted); pointer-events: none; }
.panel-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
.panel-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
</style>
