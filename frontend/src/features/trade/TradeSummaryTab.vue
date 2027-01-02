<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import * as echarts from 'echarts';
import type { ECharts } from 'echarts';
import { formatMoney, formatNumber, formatRatio } from '@/core/format';
import { useDictStore } from '@/stores/dict';
import { fetchTradeSummary } from './api';
import {
  buildDailyTradeOption,
  buildTradeDistOption,
  type TradeDistChartType,
} from './tradeSummaryChartOption';
import type { TradeDistSliceDto, TradeSummaryDimension, TradeSummaryDto } from './types';

const DIMENSION_OPTIONS: { label: string; value: TradeSummaryDimension }[] = [
  { label: '交易方向', value: 'TRAN_SIDE' },
  { label: '交易场所', value: 'TRADE_MARKET' },
  { label: '交易对手', value: 'COUNTER_PARTY' },
  { label: '资产大类', value: 'SEC_TYPE' },
  { label: '申万行业', value: 'INDUSTRY_SW' },
];

const props = defineProps<{ portIds: string[]; dateRange: [string, string]; refreshTick: number }>();
const summary = ref<TradeSummaryDto | null>(null);
const loading = ref(false);
const dimension = ref<TradeSummaryDimension>('TRAN_SIDE');
const chartType = ref<TradeDistChartType>('bar');
const dictStore = useDictStore();
const dailyChartEl = ref<HTMLDivElement | null>(null);
const distChartEl = ref<HTMLDivElement | null>(null);
let dailyChart: ECharts | null = null;
let distChart: ECharts | null = null;
let requestSeq = 0;

const dailyPoints = computed(() => summary.value?.dailySeries ?? []);
const distributions = computed(() => summary.value?.distributions ?? []);

/** 分布维度对应的字典类型（仅展示翻译，图表点击无联动传参）。 */
const distDictType = computed<string | null>(() => {
  if (dimension.value === 'TRAN_SIDE') return 'TRAN_SIDE';
  if (dimension.value === 'TRADE_MARKET') return 'TRADE_MARKET';
  return null;
});

function displayCategory(category: string | null | undefined): string {
  if (!category) return '--';
  const dictType = distDictType.value;
  return dictType ? dictStore.translateDict(dictType, category) : category;
}

function kpiCount(value: number | undefined): string {
  return formatNumber(value ?? null, 0);
}

function kpiMoney(value: TradeSummaryDto['totalAmount']): string {
  return formatMoney(value ?? null);
}

function sliceCount(value: number): string {
  return formatNumber(value, 0);
}

function sliceRatio(value: TradeDistSliceDto['amountRatio']): string {
  return formatRatio(value ?? null, true);
}

async function loadSummary(): Promise<void> {
  const seq = ++requestSeq;
  const [startDate, endDate] = props.dateRange;
  if (props.portIds.length === 0 || !startDate || !endDate) {
    summary.value = null;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const data = await fetchTradeSummary({
      portIds: props.portIds,
      startDate,
      endDate,
      dimension: dimension.value,
    });
    if (seq !== requestSeq) return;
    summary.value = data;
  } catch {
    if (seq === requestSeq) summary.value = null;
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

function renderDailyChart(): void {
  if (!dailyChartEl.value) return;
  if (!dailyChart) {
    dailyChart = echarts.init(dailyChartEl.value);
  }
  if (dailyPoints.value.length === 0) {
    dailyChart.clear();
    return;
  }
  dailyChart.setOption(buildDailyTradeOption(dailyPoints.value), true);
}

function renderDistChart(): void {
  if (!distChartEl.value) return;
  if (!distChart) {
    distChart = echarts.init(distChartEl.value);
  }
  if (distributions.value.length === 0) {
    distChart.clear();
    return;
  }
  const labelFor = distDictType.value
    ? (category: string): string => dictStore.translateDict(distDictType.value ?? '', category)
    : undefined;
  distChart.setOption(buildTradeDistOption(distributions.value, chartType.value, labelFor), true);
}

function renderCharts(): void {
  renderDailyChart();
  renderDistChart();
}

function handleResize(): void {
  dailyChart?.resize();
  distChart?.resize();
}

watch(
  [() => props.portIds.join(','), () => props.dateRange.join(','), dimension, () => props.refreshTick],
  () => {
    void loadSummary();
  },
  { immediate: true },
);
watch([summary, dimension, chartType, () => dictStore.index], () => {
  void nextTick(renderCharts);
}, { deep: true });

onMounted(() => {
  window.addEventListener('resize', handleResize);
  void nextTick(renderCharts);
});
onUnmounted(() => {
  window.removeEventListener('resize', handleResize);
  if (dailyChart) {
    dailyChart.dispose();
    dailyChart = null;
  }
  if (distChart) {
    distChart.dispose();
    distChart = null;
  }
});
</script>

<template>
  <div class="summary-tab">
    <div v-loading="loading" class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">总成交笔数</div>
        <div class="kpi-value">{{ kpiCount(summary?.totalCount) }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">成交总额</div>
        <div class="kpi-value">{{ kpiMoney(summary?.totalAmount) }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">费用合计</div>
        <div class="kpi-value">{{ kpiMoney(summary?.totalFee) }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">涉及证券数</div>
        <div class="kpi-value">{{ kpiCount(summary?.secCount) }}</div>
      </div>
    </div>
    <div class="kpi-hint">
      仅统计未撤销直投资产交易（TRAN_SIDE LIKE 'T%'）
    </div>

    <div class="chart-panel">
      <div class="panel-head">
        <span class="panel-title">按日成交走势</span>
        <span class="panel-sub">{{ props.dateRange[0] || '--' }} 至 {{ props.dateRange[1] || '--' }}</span>
      </div>
      <div v-loading="loading" class="chart-wrap">
        <div ref="dailyChartEl" class="daily-chart" />
        <div v-if="!loading && dailyPoints.length === 0" class="chart-empty">
          暂无成交走势数据
        </div>
      </div>
    </div>

    <div class="dist-panel">
      <div class="dist-toolbar">
        <el-radio-group v-model="dimension" size="small">
          <el-radio-button v-for="item in DIMENSION_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
        <el-radio-group v-model="chartType" size="small">
          <el-radio-button value="bar">条形图</el-radio-button>
          <el-radio-button value="pie">饼图</el-radio-button>
        </el-radio-group>
      </div>
      <div class="dist-main">
        <div v-loading="loading" class="chart-wrap dist-chart-wrap">
          <div ref="distChartEl" class="dist-chart" />
          <div v-if="!loading && distributions.length === 0" class="chart-empty">
            暂无分布数据
          </div>
        </div>
        <div class="dist-table-panel">
          <el-table
            v-loading="loading"
            :data="distributions"
            border stripe size="small"
            empty-text="暂无分布数据"
            row-key="category"
          >
            <el-table-column label="分类" min-width="140">
              <template #default="{ row }">
                {{ displayCategory(row.category) }}
              </template>
            </el-table-column>
            <el-table-column label="成交金额" align="right" min-width="120">
              <template #default="{ row }">
                {{ kpiMoney(row.totalAmount) }}
              </template>
            </el-table-column>
            <el-table-column label="费用合计" align="right" min-width="110">
              <template #default="{ row }">
                {{ kpiMoney(row.totalFee) }}
              </template>
            </el-table-column>
            <el-table-column label="金额占比" align="right" min-width="100">
              <template #default="{ row }">
                {{ sliceRatio(row.amountRatio) }}
              </template>
            </el-table-column>
            <el-table-column label="笔数" align="right" width="90">
              <template #default="{ row }">
                {{ sliceCount(row.tradeCount) }}
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.summary-tab { display: flex; flex-direction: column; gap: 12px; }
.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.kpi-card { padding: 14px 16px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.kpi-label { font-size: 12px; color: var(--color-muted); }
.kpi-value { margin-top: 6px; font-size: 20px; font-weight: 600; color: var(--color-ink); }
.kpi-hint { margin-top: -6px; font-size: 12px; color: var(--color-muted); }
.chart-panel, .dist-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; display: flex; flex-direction: column; gap: 10px; }
.panel-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.panel-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
.panel-sub { font-size: 12px; color: var(--color-muted); }
.chart-wrap { position: relative; }
.daily-chart { width: 100%; height: 300px; }
.dist-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
.dist-main { display: grid; grid-template-columns: minmax(320px, 0.9fr) minmax(0, 1.1fr); gap: 12px; }
.dist-chart-wrap { min-height: 320px; }
.dist-chart { width: 100%; height: 320px; }
.chart-empty { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--color-muted); pointer-events: none; }
@media (max-width: 960px) {
  .kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .dist-main { grid-template-columns: minmax(0, 1fr); }
}
</style>
