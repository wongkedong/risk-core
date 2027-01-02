<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import * as echarts from 'echarts';
import type { ECharts } from 'echarts';
import { Grid, PieChart } from '@element-plus/icons-vue';
import { formatMoney, formatNumber, formatRatio, formatText } from '@/core/format';
import { useContextStore } from '@/stores/context';
import { fetchHoldingAllocation, fetchHoldingAllocationDetails } from './api';
import { buildPieOption, buildTreemapOption } from './allocationChartOption';
import { useCategoryDict } from './categoryDict';
import type { AllocationChartType, AllocationDimension, AllocationSliceDto, HoldingDetailRowDto, PenetrationMode } from './types';

interface DetailColumn { label: string; key: keyof HoldingDetailRowDto; kind: 'text' | 'number' | 'money' | 'ratio' | 'port'; minWidth: number }
interface ChartClickParams { name?: unknown }

const DIMENSION_OPTIONS: { label: string; value: AllocationDimension }[] = [
  { label: '金融产品大类', value: 'SEC_TYPE' },
  { label: '金融产品二级分类', value: 'SEC_TYPE2' },
  { label: '申万一级行业', value: 'INDUSTRY_SW' },
  { label: '会计分类', value: 'ACCOUNT_CLASS_TYPE' },
  { label: '币种', value: 'CURRENCY' },
];
const DETAIL_COLUMNS: DetailColumn[] = [
  { label: '产品', key: 'portName', kind: 'port', minWidth: 150 },
  { label: '证券代码', key: 'secId', kind: 'text', minWidth: 100 },
  { label: '证券名称', key: 'secName', kind: 'text', minWidth: 130 },
  { label: '分类', key: 'category', kind: 'text', minWidth: 110 },
  { label: '会计分类', key: 'accountClassType', kind: 'text', minWidth: 120 },
  { label: '穿透类型', key: 'penetrateType', kind: 'text', minWidth: 100 },
  { label: '持仓数量', key: 'holdingAmount', kind: 'number', minWidth: 110 },
  { label: '全价市值', key: 'fullMv', kind: 'money', minWidth: 120 },
  { label: '全价成本', key: 'fullCost', kind: 'money', minWidth: 120 },
  { label: '估值增值', key: 'gainloss', kind: 'money', minWidth: 110 },
  { label: '占总市值比', key: 'mvRatio', kind: 'ratio', minWidth: 110 },
  { label: '占净资产比', key: 'navRatio', kind: 'ratio', minWidth: 110 },
];
const PAGE_SIZES = [20, 50, 100, 200];

const props = defineProps<{ penetrationMode: PenetrationMode; refreshTick: number }>();
const context = useContextStore();
const dimension = ref<AllocationDimension>('SEC_TYPE');
const chartType = ref<AllocationChartType>('pie');
const selectedCategory = ref<string | null>(null);
const slices = ref<AllocationSliceDto[]>([]);
const totalFullMv = ref<number | string | null>(null);
const details = ref<HoldingDetailRowDto[]>([]);
const allocationLoading = ref(false);
const detailLoading = ref(false);
const detailTotal = ref(0);
const detailPage = ref(1);
const detailSize = ref(20);
const chartEl = ref<HTMLDivElement | null>(null);
let chart: ECharts | null = null;
let allocationSeq = 0;
let detailSeq = 0;

function baseQuery(): { portIds: string[]; bizDate: string } | null {
  const portIds = [...context.selectedPortIds];
  const bizDate = context.dateRange[1] ?? '';
  return portIds.length === 0 || !bizDate ? null : { portIds, bizDate };
}

const {
  dictStore, displayCategory, chartLabelFor, buildLabelIndex,
} = useCategoryDict(dimension);

/** 图表展示名 -> 原始码值映射：点击联动回查 rawCode，严禁把中文传给后端。 */
const labelToCategory = computed<Map<string, string>>(() =>
  buildLabelIndex(slices.value.map((slice) => slice.category)));

async function loadAllocation(): Promise<void> {
  const base = baseQuery();
  const seq = ++allocationSeq;
  if (!base) {
    slices.value = [];
    totalFullMv.value = null;
    allocationLoading.value = false;
    return;
  }
  allocationLoading.value = true;
  try {
    const data = await fetchHoldingAllocation({
      ...base, penetrationMode: props.penetrationMode, dimension: dimension.value,
    });
    if (seq !== allocationSeq) return;
    slices.value = data?.slices ?? [];
    totalFullMv.value = data?.totalFullMv ?? null;
  } catch {
    if (seq === allocationSeq) { slices.value = []; totalFullMv.value = null; }
  } finally {
    if (seq === allocationSeq) allocationLoading.value = false;
  }
}

async function loadDetails(): Promise<void> {
  const base = baseQuery();
  const seq = ++detailSeq;
  if (!base) {
    details.value = [];
    detailTotal.value = 0;
    detailLoading.value = false;
    return;
  }
  detailLoading.value = true;
  try {
    const result = await fetchHoldingAllocationDetails({
      ...base, penetrationMode: props.penetrationMode, dimension: dimension.value,
      category: selectedCategory.value, page: detailPage.value, size: detailSize.value,
    });
    if (seq !== detailSeq) return;
    details.value = result?.items ?? [];
    detailTotal.value = result?.total ?? 0;
  } catch {
    if (seq === detailSeq) { details.value = []; detailTotal.value = 0; }
  } finally {
    if (seq === detailSeq) detailLoading.value = false;
  }
}

function refreshAll(): void { void Promise.all([loadAllocation(), loadDetails()]); }

function toggleCategory(category: string): void {
  selectedCategory.value = selectedCategory.value === category ? null : category;
  detailPage.value = 1;
  void loadDetails();
}

function clearCategory(): void {
  if (selectedCategory.value === null) return;
  selectedCategory.value = null;
  detailPage.value = 1;
  void loadDetails();
}

function handleSliceClick(row: AllocationSliceDto): void { toggleCategory(row.category); }

function sliceRowClass({ row }: { row: AllocationSliceDto }): string {
  return selectedCategory.value === row.category ? 'is-selected-slice' : '';
}

function detailCell(row: HoldingDetailRowDto, col: DetailColumn): string {
  const value = row[col.key];
  if (col.kind === 'text') {
    const raw = typeof value === 'string' ? value : null;
    if (col.key === 'accountClassType') {
      return dictStore.translateDict('ACCOUNT_CLASS_TYPE', raw);
    }
    if (col.key === 'penetrateType') {
      return dictStore.translateDict('PENETRATE_TYPE', raw);
    }
    return formatText(raw);
  }
  if (col.kind === 'ratio') return formatRatio(value, true);
  if (col.kind === 'number') return formatNumber(value, 2);
  return formatMoney(value);
}

function handleDetailPageChange(nextPage: number): void { detailPage.value = nextPage; void loadDetails(); }
function handleDetailSizeChange(nextSize: number): void { detailSize.value = nextSize; detailPage.value = 1; void loadDetails(); }

function handleChartClick(params: unknown): void {
  if (typeof params !== 'object' || params === null) return;
  const name = (params as ChartClickParams).name;
  if (typeof name !== 'string' || name.length === 0) return;
  // 图表展示名可能是翻译标签，联动过滤回查原始码值
  const raw = labelToCategory.value.get(name) ?? name;
  toggleCategory(raw);
}

function renderChart(): void {
  if (!chartEl.value) return;
  if (!chart) {
    chart = echarts.init(chartEl.value);
    chart.on('click', handleChartClick);
  }
  if (slices.value.length === 0) { chart.clear(); return; }
  const labelFor = chartLabelFor();
  const option = chartType.value === 'pie'
    ? buildPieOption(slices.value, selectedCategory.value, labelFor ?? undefined)
    : buildTreemapOption(slices.value, selectedCategory.value, labelFor ?? undefined);
  chart.setOption(option, true);
}

function handleResize(): void { chart?.resize(); }

watch(
  [() => context.selectedPortIds.join(','), () => context.dateRange[1],
    () => props.penetrationMode, dimension, () => props.refreshTick],
  () => {
    selectedCategory.value = null;
    detailPage.value = 1;
    refreshAll();
  },
  { immediate: true },
);
watch([slices, selectedCategory, chartType, () => dictStore.index], () => { void nextTick(renderChart); }, { deep: true });

onMounted(() => {
  window.addEventListener('resize', handleResize);
  void nextTick(renderChart);
});
onUnmounted(() => {
  window.removeEventListener('resize', handleResize);
  if (chart) { chart.dispose(); chart = null; }
});
</script>

<template>
  <div class="allocation-tab">
    <div class="allocation-toolbar">
      <div class="toolbar-left">
        <el-select v-model="dimension" size="small" class="dimension-select">
          <el-option v-for="item in DIMENSION_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-radio-group v-model="chartType" size="small">
          <el-radio-button value="pie"><el-icon><PieChart /></el-icon>饼图</el-radio-button>
          <el-radio-button value="treemap"><el-icon><Grid /></el-icon>矩形树图</el-radio-button>
        </el-radio-group>
      </div>
      <span class="cutoff-hint">截面日 {{ context.dateRange[1] || '--' }}</span>
    </div>

    <div class="allocation-main">
      <div v-loading="allocationLoading" class="chart-panel">
        <div ref="chartEl" class="allocation-chart" />
        <div v-if="!allocationLoading && slices.length === 0" class="chart-empty">暂无资产配置数据</div>
      </div>
      <div class="summary-panel">
        <div class="panel-head">
          <span class="panel-title">分类汇总</span>
          <span class="summary-total">总全价市值：{{ formatMoney(totalFullMv) }}</span>
        </div>
        <el-table v-loading="allocationLoading" :data="slices" border stripe size="small"
          empty-text="暂无资产配置数据" row-key="category" :row-class-name="sliceRowClass"
          @row-click="handleSliceClick">
          <el-table-column label="分类名称" min-width="140">
            <template #default="{ row }">{{ displayCategory(row.category) }}</template>
          </el-table-column>
          <el-table-column label="全价市值" align="right" min-width="120">
            <template #default="{ row }">{{ formatMoney(row.fullMv) }}</template>
          </el-table-column>
          <el-table-column label="占总市值比" align="right" min-width="110">
            <template #default="{ row }">{{ formatRatio(row.mvRatio, true) }}</template>
          </el-table-column>
          <el-table-column label="条数" prop="holdingCount" align="right" width="80" />
        </el-table>
      </div>
    </div>

    <div class="details-panel">
      <div class="panel-head">
        <span class="panel-title">持仓明细</span>
        <div v-if="selectedCategory" class="filter-area">
          <el-tag closable type="primary" @close="clearCategory">
            已选分类：{{ displayCategory(selectedCategory) }}
          </el-tag>
          <el-button link type="primary" size="small" @click="clearCategory">清除过滤</el-button>
        </div>
      </div>
      <el-table v-loading="detailLoading" :data="details" border stripe size="small" empty-text="暂无持仓明细">
        <el-table-column v-for="col in DETAIL_COLUMNS" :key="col.key" :label="col.label"
          :min-width="col.minWidth" :align="col.kind === 'text' || col.kind === 'port' ? 'left' : 'right'">
          <template #default="{ row }">
            <div v-if="col.kind === 'port'" class="port-cell">
              <span>{{ formatText(row.portName || row.portId) }}</span>
              <span class="port-id">{{ formatText(row.portId) }}</span>
            </div>
            <span v-else :class="{ 'tabular-nums': col.kind !== 'text' }">{{ detailCell(row, col) }}</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-wrap">
        <el-pagination :current-page="detailPage" :page-size="detailSize" :page-sizes="PAGE_SIZES"
          :total="detailTotal" layout="total, sizes, prev, pager, next, jumper"
          @current-change="handleDetailPageChange" @size-change="handleDetailSizeChange" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.allocation-tab { display: flex; flex-direction: column; gap: 12px; }
.allocation-toolbar, .chart-panel, .summary-panel, .details-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.allocation-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
.toolbar-left, .filter-area { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.dimension-select { width: 170px; }
.cutoff-hint, .summary-total { font-size: 12px; color: var(--color-muted); }
.allocation-main { display: grid; grid-template-columns: minmax(320px, 0.9fr) minmax(0, 1.1fr); gap: 12px; }
.chart-panel, .details-panel { position: relative; display: flex; flex-direction: column; gap: 10px; }
.allocation-chart { width: 100%; height: 320px; }
.chart-empty { position: absolute; inset: 12px; display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--color-muted); pointer-events: none; }
.panel-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 4px; }
.panel-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
.port-cell { display: flex; flex-direction: column; line-height: 1.35; }
.port-id { font-size: 12px; color: var(--color-muted); }
.pagination-wrap { display: flex; justify-content: flex-end; }
:deep(.is-selected-slice) td { background: var(--color-primary-soft) !important; }
@media (max-width: 960px) { .allocation-main { grid-template-columns: minmax(0, 1fr); } }
</style>
