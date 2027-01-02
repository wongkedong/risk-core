<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import MetricDataTable from '@/components/MetricDataTable.vue';
import MetricTemplateBar from '@/components/MetricTemplateBar.vue';
import MetricTemplateModal from '@/components/MetricTemplateModal.vue';
import MetricTrendPanel from '@/components/MetricTrendPanel.vue';
import type { PortfolioMetricTrendSeries, SaveMetricTemplatePayload } from '@/core/metricGrouping';
import { useContextStore } from '@/stores/context';
import { useMetricStore } from '@/stores/metric';
import { fetchOverviewRecords, fetchOverviewTrends } from './api';
import { downloadBlobFile } from '@/core/fileDownload';
import type { OverviewMetricRow } from './types';
type OverviewView = 'table' | 'chart';
const MODULE_KEY = 'overview';
const context = useContextStore();
const metricStore = useMetricStore();
const bucket = computed(() => metricStore.getBucket(MODULE_KEY));
const catalog = computed(() => bucket.value.catalog);
const templates = computed(() => bucket.value.templates);
const activeTemplateId = computed(() => bucket.value.activeTemplateId);
const activeTemplate = computed(() => metricStore.activeTemplate(MODULE_KEY));
const trendCodes = computed(() => activeTemplate.value?.trendMetricCodes ?? []);
const hasTrends = computed(() => trendCodes.value.length > 0);
const metricCodes = computed(() => activeTemplate.value?.metricCodes ?? []);
const rows = ref<OverviewMetricRow[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(50);
const loading = ref(false);
const exporting = ref(false);
const dates = ref<string[]>([]);
const series = ref<PortfolioMetricTrendSeries[]>([]);
const trendLoading = ref(false);
const activeView = ref<OverviewView>('table');
const modalVisible = ref(false);
const saving = ref(false);
let tableSeq = 0;
let trendSeq = 0;
let lastTableKey = '';
let lastTrendKey = '';
const showDateColumn = computed(() => {
  const byCode = new Map(catalog.value.map((def) => [def.metricCode, def]));
  return metricCodes.value.some((code) => (byCode.get(code)?.sourceGroup ?? 'BASE_INFO') !== 'BASE_INFO');
});
function queryKey(): string {
  const parts = [context.selectedPortIds.join(','), context.dateRange[0], context.dateRange[1]];
  parts.push(`${activeTemplateId.value ?? ''}`, String(context.refreshTick));
  return parts.join('|');
}
function tableKey(): string {
  return `${queryKey()}|${page.value}|${size.value}`;
}

function currentQuery(): { portIds: string[]; startDate: string; endDate: string; tplId: number } | null {
  const [startDate, endDate] = context.dateRange;
  const portIds = [...context.selectedPortIds];
  const tpl = activeTemplate.value;
  if (portIds.length === 0 || !startDate || !endDate || !tpl) return null;
  return { portIds, startDate, endDate, tplId: tpl.id };
}

async function loadRecords(): Promise<void> {
  const query = currentQuery();
  if (!query) {
    rows.value = [];
    total.value = 0;
    lastTableKey = '';
    loading.value = false;
    return;
  }
  const seq = ++tableSeq;
  loading.value = true;
  try {
    const result = await fetchOverviewRecords({
      portIds: query.portIds, startDate: query.startDate, endDate: query.endDate,
      templateId: query.tplId, page: page.value, size: size.value,
    });
    if (seq !== tableSeq) return;
    rows.value = result?.items ?? [];
    total.value = result?.total ?? 0;
    lastTableKey = tableKey();
  } finally {
    if (seq === tableSeq) loading.value = false;
  }
}

async function loadTrends(): Promise<void> {
  if (!hasTrends.value) return;
  const query = currentQuery();
  if (!query) {
    dates.value = [];
    series.value = [];
    lastTrendKey = '';
    trendLoading.value = false;
    return;
  }
  const seq = ++trendSeq;
  trendLoading.value = true;
  try {
    const trend = await fetchOverviewTrends({
      portIds: query.portIds, startDate: query.startDate, endDate: query.endDate,
      templateId: query.tplId,
    });
    if (seq !== trendSeq) return;
    dates.value = trend?.dates ?? [];
    series.value = trend?.series ?? [];
    lastTrendKey = queryKey();
  } finally {
    if (seq === trendSeq) trendLoading.value = false;
  }
}

function switchView(value: unknown): void {
  if (value !== 'table' && value !== 'chart') return;
  if (value === 'chart' && !hasTrends.value) return;
  if (activeView.value === value) return;
  activeView.value = value;
  if (value === 'chart') {
    if (lastTrendKey !== queryKey()) void loadTrends();
  } else if (lastTableKey !== tableKey()) {
    void loadRecords();
  }
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void loadRecords();
}

function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void loadRecords();
}

async function handleExportCsv(): Promise<void> {
  const query = currentQuery();
  if (!query || exporting.value) return;
  exporting.value = true;
  try {
    await downloadBlobFile('/api/analytics/overview/export', {
      portIds: query.portIds,
      startDate: query.startDate,
      endDate: query.endDate,
      templateId: query.tplId,
    }, `overview_${query.startDate}_${query.endDate}.csv`);
  } finally {
    exporting.value = false;
  }
}

async function runSaving(action: () => Promise<unknown>, closeModal = false): Promise<void> {
  saving.value = true;
  try {
    await action();
    if (closeModal) modalVisible.value = false;
  } finally {
    saving.value = false;
  }
}

function handleCreate(payload: SaveMetricTemplatePayload): Promise<void> {
  return runSaving(() => metricStore.createTemplate(MODULE_KEY, payload), true);
}
function handleUpdate(id: number, payload: SaveMetricTemplatePayload): Promise<void> {
  return runSaving(() => metricStore.updateTemplate(MODULE_KEY, id, payload), true);
}
function handleCopy(id: number, templateName: string): Promise<void> {
  return runSaving(() => metricStore.copyTemplate(MODULE_KEY, id, templateName));
}
function handleDelete(id: number): Promise<void> {
  return metricStore.deleteTemplate(MODULE_KEY, id);
}
function handleSetDefault(id: number): Promise<void> {
  return metricStore.setDefaultTemplate(MODULE_KEY, id);
}

watch(
  [() => context.selectedPortIds.join(','), () => context.dateRange.join(','),
    activeTemplateId, () => context.refreshTick],
  () => {
    page.value = 1;
    lastTableKey = '';
    lastTrendKey = '';
    if (activeView.value === 'chart' && !hasTrends.value) activeView.value = 'table';
    if (activeView.value === 'chart') void loadTrends();
    else void loadRecords();
  },
  { immediate: true },
);
onMounted(async () => {
  try {
    await metricStore.ensureLoaded(MODULE_KEY);
  } catch {
    // core/http.ts 已统一提示错误
  }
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
          组合 {{ context.selectedPortIds.length }} 个 · 区间 {{ context.dateRange[0] || '--' }} 至 {{ context.dateRange[1] || '--' }}
        </div>
      </div>
      <div class="head-tools">
        <MetricTemplateBar
          :templates="templates"
          :active-template-id="activeTemplateId"
          :loading="bucket.loading"
          @select="metricStore.selectTemplate(MODULE_KEY, $event)"
          @open-modal="modalVisible = true"
        />
        <el-tooltip
          :disabled="hasTrends"
          content="当前模板未配置走势指标"
          placement="bottom"
        >
          <el-radio-group
            :model-value="activeView"
            size="small"
            @update:model-value="switchView"
          >
            <el-radio-button value="table">
              数据表格
            </el-radio-button>
            <el-radio-button
              value="chart"
              :disabled="!hasTrends"
            >
              趋势图表
            </el-radio-button>
          </el-radio-group>
        </el-tooltip>
      </div>
    </div>

    <MetricDataTable
      v-if="activeView === 'table'"
      :catalog="catalog"
      :selected-codes="metricCodes"
      :rows="rows"
      :total="total"
      :page="page"
      :size="size"
      :show-date-column="showDateColumn"
      :loading="loading"
      :export-loading="exporting"
      @update:page="handlePageChange"
      @update:size="handleSizeChange"
      @export-csv="handleExportCsv"
    />

    <MetricTrendPanel
      v-else
      :catalog="catalog"
      :trend-codes="trendCodes"
      :dates="dates"
      :series="series"
      :portfolio-count="context.selectedPortIds.length"
      :loading="trendLoading"
    />

    <MetricTemplateModal
      v-model:visible="modalVisible"
      :catalog="catalog"
      :templates="templates"
      :active-template-id="activeTemplateId"
      :saving="saving"
      :module-key="MODULE_KEY"
      @create="handleCreate"
      @update="handleUpdate"
      @delete="handleDelete"
      @copy="handleCopy"
      @set-default="handleSetDefault"
    />
  </div>
</template>

<style scoped>
.overview-page { display: flex; flex-direction: column; gap: 16px; }
.section-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; }
.head-tools { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
.section-title { margin: 0 0 4px; font-size: 18px; font-weight: 600; color: var(--color-ink); }
.section-subtab { font-size: 12px; color: var(--color-muted); }
</style>
