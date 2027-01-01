<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, watch, type ComponentPublicInstance } from 'vue';
import * as echarts from 'echarts';
import type { ECharts, EChartsOption } from 'echarts';
import { formatAxisNumber, formatMetricValue } from '@/core/format';
import {
  groupTrendsByFormatType,
  groupTrendsByMetric,
  type MetricDefDto,
  type MetricTrendSeries,
  type PortfolioMetricTrendSeries,
  type RangeKey,
} from '@/core/metricGrouping';

type SeriesInput = MetricTrendSeries | PortfolioMetricTrendSeries;

interface ChartLine {
  name: string;
  values: (number | string | null)[];
}

interface ChartCard {
  key: string;
  title: string;
  formatType: string;
  decimals: number;
  unit: string;
  lines: ChartLine[];
}

const props = withDefaults(defineProps<{
  catalog: MetricDefDto[];
  trendCodes: string[];
  dates: string[];
  series: SeriesInput[];
  portfolioCount?: number;
  rangeKey?: RangeKey | null;
  loading?: boolean;
}>(), {
  portfolioCount: 1,
  rangeKey: null,
  loading: false,
});

const emit = defineEmits<{
  changeRange: [key: RangeKey];
}>();

const RANGE_KEYS: RangeKey[] = ['1M', '3M', '6M', '1Y', 'YTD'];
const RANGE_LABELS: Record<RangeKey, string> = {
  '1M': '近1月', '3M': '近3月', '6M': '近6月', '1Y': '近1年', YTD: '今年以来',
};

function seriesPortLabel(item: SeriesInput, fallback: string): string {
  if ('portName' in item && item.portName) return item.portName;
  if ('portId' in item && item.portId) return item.portId;
  return fallback;
}

const cards = computed<ChartCard[]>(() => {
  if (props.portfolioCount > 1) {
    return groupTrendsByMetric(props.catalog, props.trendCodes).map((group) => ({
      key: `metric:${group.metricCode}`,
      title: group.metricName,
      formatType: String(group.formatType),
      decimals: group.metric.decimalPlaces,
      unit: group.metric.unit,
      lines: props.series
        .filter((item) => item.metricCode === group.metricCode)
        .map((item) => ({
          name: seriesPortLabel(item, group.metricName),
          values: item.values ?? [],
        })),
    }));
  }
  const byCode = new Map(props.series.map((item) => [item.metricCode, item]));
  return groupTrendsByFormatType(props.catalog, props.trendCodes).map((group) => ({
    key: `format:${String(group.formatType)}`,
    title: group.title,
    formatType: String(group.formatType),
    decimals: group.metrics[0]?.decimalPlaces ?? 2,
    unit: group.metrics[0]?.unit ?? '',
    lines: group.metrics.map((metric) => ({
      name: metric.metricName,
      values: byCode.get(metric.metricCode)?.values ?? [],
    })),
  }));
});

const charts = new Map<string, ECharts>();
const elements = new Map<string, HTMLDivElement>();

function setChartEl(key: string, el: Element | ComponentPublicInstance | null): void {
  if (el instanceof HTMLDivElement) elements.set(key, el);
  else elements.delete(key);
}

function toChartNumber(val: number | string | null | undefined): number | null {
  if (val === null || val === undefined) return null;
  const num = typeof val === 'number' ? val : Number(val.trim());
  return Number.isFinite(num) ? num : null;
}

function buildOption(card: ChartCard): EChartsOption {
  return {
    animation: false,
    grid: { left: 16, right: 24, top: 48, bottom: 36, containLabel: true },
    legend: {
      data: card.lines.map((line) => line.name),
      top: 8,
      right: 16,
      textStyle: { color: '#1E293B', fontSize: 12 },
    },
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      textStyle: { color: '#1E293B', fontSize: 12 },
      valueFormatter: (value: unknown) => (
        typeof value === 'number'
          ? formatMetricValue(value, null, card.formatType, card.decimals, card.unit)
          : '--'
      ),
    },
    xAxis: {
      type: 'category',
      data: props.dates,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#E2E8F0' } },
      axisLabel: { color: '#64748B', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#E2E8F0' } },
      axisLabel: {
        color: '#64748B',
        fontSize: 11,
        formatter: (value: number) => formatAxisNumber(value, card.decimals),
      },
    },
    series: card.lines.map((line) => ({
      name: line.name,
      type: 'line' as const,
      data: line.values.map((value) => toChartNumber(value)),
      showSymbol: false,
      connectNulls: false,
    })),
  };
}

function renderCharts(): void {
  const activeKeys = new Set<string>();
  for (const card of cards.value) {
    activeKeys.add(card.key);
    const el = elements.get(card.key);
    if (!el) continue;
    const chart = charts.get(card.key) ?? echarts.init(el);
    charts.set(card.key, chart);
    chart.setOption(buildOption(card), true);
  }
  for (const [key, chart] of charts.entries()) {
    if (!activeKeys.has(key)) {
      chart.dispose();
      charts.delete(key);
    }
  }
}

function handleResize(): void {
  for (const chart of charts.values()) chart.resize();
}

watch([cards, () => props.dates, () => props.series], () => {
  void nextTick(renderCharts);
}, { deep: true });

onMounted(() => {
  window.addEventListener('resize', handleResize);
  void nextTick(renderCharts);
});

onUnmounted(() => {
  window.removeEventListener('resize', handleResize);
  for (const chart of charts.values()) chart.dispose();
  charts.clear();
  elements.clear();
});
</script>

<template>
  <div
    v-if="cards.length > 0"
    v-loading="loading"
    class="trend-panel"
  >
    <div
      v-if="rangeKey"
      class="trend-head"
    >
      <div class="range-buttons">
        <el-button
          v-for="key in RANGE_KEYS"
          :key="key"
          size="small"
          :type="rangeKey === key ? 'primary' : 'default'"
          @click="emit('changeRange', key)"
        >
          {{ RANGE_LABELS[key] }}
        </el-button>
      </div>
    </div>
    <div
      class="trend-groups"
      :class="{ 'two-col': cards.length >= 2 }"
    >
      <div
        v-for="card in cards"
        :key="card.key"
        class="trend-card"
      >
        <div class="trend-title">
          {{ card.title }}
        </div>
        <div
          :ref="(el) => setChartEl(card.key, el)"
          class="trend-chart"
        />
      </div>
    </div>
    <div
      v-if="dates.length === 0 && !loading"
      class="trend-empty"
    >
      区间内暂无走势数据
    </div>
  </div>
</template>

<style scoped>
.trend-panel { display: flex; flex-direction: column; gap: 12px; }
.trend-head { display: flex; align-items: center; justify-content: flex-end; }
.range-buttons { display: flex; flex-wrap: wrap; gap: 8px; }
.trend-groups { display: grid; grid-template-columns: minmax(0, 1fr); gap: 12px; }
.trend-groups.two-col { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.trend-card { padding: 16px 18px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.trend-title { font-size: 14px; font-weight: 600; color: var(--color-ink); margin-bottom: 10px; }
.trend-chart { width: 100%; height: 280px; }
.trend-empty { font-size: 12px; color: var(--color-muted); text-align: center; margin-top: -4px; }
@media (max-width: 960px) { .trend-groups.two-col { grid-template-columns: minmax(0, 1fr); } }
</style>
