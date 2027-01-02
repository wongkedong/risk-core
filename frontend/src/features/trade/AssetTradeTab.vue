<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import MetricDataTable from '@/components/MetricDataTable.vue';
import MetricTemplateBar from '@/components/MetricTemplateBar.vue';
import MetricTemplateModal from '@/components/MetricTemplateModal.vue';
import type { SaveMetricTemplatePayload } from '@/core/metricGrouping';
import { useMetricStore } from '@/stores/metric';
import { useDictStore } from '@/stores/dict';
import { fetchTradeRecords } from './api';
import { downloadBlobFile } from '@/core/fileDownload';
import type { TradeMetricRow } from './types';

const MODULE_KEY = 'trade';
const props = defineProps<{
  portIds: string[];
  dateRange: [string, string];
  refreshTick: number;
}>();

const metricStore = useMetricStore();
const dictStore = useDictStore();
const bucket = computed(() => metricStore.getBucket(MODULE_KEY));
const catalog = computed(() => bucket.value.catalog);
const templates = computed(() => bucket.value.templates);
const activeTemplateId = computed(() => bucket.value.activeTemplateId);
const activeTemplate = computed(() => metricStore.activeTemplate(MODULE_KEY));
const metricCodes = computed(() => activeTemplate.value?.metricCodes ?? []);

const rows = ref<TradeMetricRow[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(50);
const loading = ref(false);
const exporting = ref(false);
const modalVisible = ref(false);
const saving = ref(false);
const tranSideFilter = ref('');
const secKeywordFilter = ref('');
const counterPartyFilter = ref('');
const includeCancelled = ref(false);
let requestSeq = 0;

const tableRows = computed(() =>
  rows.value.map((row) => ({ ...row, bizDate: row.tranDate })),
);

function hasTemplate(): boolean {
  return activeTemplate.value !== null;
}

async function loadRows(): Promise<void> {
  const [startDate, endDate] = props.dateRange;
  const seq = ++requestSeq;
  if (props.portIds.length === 0 || !startDate || !endDate || !hasTemplate()) {
    rows.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const result = await fetchTradeRecords({
      portIds: [...props.portIds],
      startDate,
      endDate,
      templateId: activeTemplate.value?.id ?? null,
      tranSides: tranSideFilter.value.trim() ? [tranSideFilter.value.trim()] : [],
      secKeyword: secKeywordFilter.value.trim() || null,
      counterParty: counterPartyFilter.value.trim() || null,
      includeCancelled: includeCancelled.value,
      page: page.value,
      size: size.value,
    });
    if (seq !== requestSeq) return;
    rows.value = result?.items ?? [];
    total.value = result?.total ?? 0;
  } catch {
    if (seq === requestSeq) {
      rows.value = [];
      total.value = 0;
    }
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

function applyFilters(): void {
  page.value = 1;
  void loadRows();
}

function handleQuery(): void {
  applyFilters();
}

function handleReset(): void {
  tranSideFilter.value = '';
  secKeywordFilter.value = '';
  counterPartyFilter.value = '';
  includeCancelled.value = false;
  applyFilters();
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void loadRows();
}

function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void loadRows();
}

async function handleExportCsv(): Promise<void> {
  const [startDate, endDate] = props.dateRange;
  if (exporting.value || props.portIds.length === 0 || !startDate || !endDate) return;
  exporting.value = true;
  try {
    await downloadBlobFile('/api/analytics/trade/records/export', {
      portIds: [...props.portIds], startDate, endDate,
      templateId: activeTemplate.value?.id ?? undefined,
      tranSides: tranSideFilter.value.trim() ? [tranSideFilter.value.trim()] : undefined,
      secKeyword: secKeywordFilter.value.trim() || undefined,
      counterParty: counterPartyFilter.value.trim() || undefined,
      includeCancelled: includeCancelled.value,
    }, `trade_asset_records_${startDate}_${endDate}.csv`);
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
  [() => props.portIds.join(','), () => props.dateRange.join(','),
    activeTemplateId, includeCancelled, () => props.refreshTick],
  () => {
    page.value = 1;
    void loadRows();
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
  <div class="asset-trade-tab">
    <div class="tab-toolbar">
      <span class="tab-summary">
        直投交易 T% · 区间 {{ dateRange[0] || '--' }} 至 {{ dateRange[1] || '--' }}
      </span>
      <MetricTemplateBar
        :templates="templates"
        :active-template-id="activeTemplateId"
        :loading="bucket.loading"
        @select="metricStore.selectTemplate(MODULE_KEY, $event)"
        @open-modal="modalVisible = true"
      />
    </div>

    <div class="filter-bar">
      <div class="filter-fields">
        <el-input
          v-model="tranSideFilter"
          size="small"
          clearable
          placeholder="交易方向码值（如 T0）"
          class="filter-input"
          @keyup.enter="handleQuery"
        />
        <el-input
          v-model="secKeywordFilter"
          size="small"
          clearable
          placeholder="证券代码/简称关键字"
          class="filter-input"
          @keyup.enter="handleQuery"
        />
        <el-input
          v-model="counterPartyFilter"
          size="small"
          clearable
          placeholder="交易对手关键字"
          class="filter-input"
          @keyup.enter="handleQuery"
        />
        <div class="cancel-switch">
          <span class="switch-label">包含已撤销交易</span>
          <el-switch
            v-model="includeCancelled"
            size="small"
          />
        </div>
      </div>
      <div class="filter-actions">
        <el-button
          size="small"
          type="primary"
          @click="handleQuery"
        >
          查询
        </el-button>
        <el-button
          size="small"
          @click="handleReset"
        >
          重置
        </el-button>
      </div>
    </div>

    <MetricDataTable
      :catalog="catalog"
      :selected-codes="metricCodes"
      :rows="tableRows"
      :total="total"
      :page="page"
      :size="size"
      :show-date-column="true"
      :show-sec-column="true"
      :loading="loading"
      :export-loading="exporting"
      :format-dict="dictStore.translateDict"
      @update:page="handlePageChange"
      @update:size="handleSizeChange"
      @export-csv="handleExportCsv"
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
.asset-trade-tab { display: flex; flex-direction: column; gap: 12px; }
.tab-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.tab-summary { font-size: 12px; color: var(--color-muted); }
.filter-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.filter-fields { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.filter-input { width: 200px; }
.cancel-switch { display: flex; align-items: center; gap: 6px; }
.switch-label { font-size: 12px; color: var(--color-muted); }
.filter-actions { display: flex; align-items: center; gap: 8px; }
</style>
