<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import MetricDataTable from '@/components/MetricDataTable.vue';
import MetricTemplateBar from '@/components/MetricTemplateBar.vue';
import MetricTemplateModal from '@/components/MetricTemplateModal.vue';
import type { SaveMetricTemplatePayload } from '@/core/metricGrouping';
import { useMetricStore } from '@/stores/metric';
import { useDictStore } from '@/stores/dict';
import { fetchFullAssets } from './api';
import { downloadBlobFile } from '@/core/fileDownload';
import type { FullAssetMetricRow, PenetrationMode } from './types';

const MODULE_KEY = 'holding';
const props = defineProps<{
  portIds: string[];
  dateRange: [string, string];
  penetrationMode: PenetrationMode;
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
const rows = ref<FullAssetMetricRow[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(50);
const loading = ref(false);
const exporting = ref(false);
const modalVisible = ref(false);
const saving = ref(false);
let requestSeq = 0;

function currentQuery(): {
  portIds: string[];
  startDate: string;
  endDate: string;
  templateId: number;
} | null {
  const [startDate, endDate] = props.dateRange;
  const portIds = [...props.portIds];
  const tpl = activeTemplate.value;
  if (portIds.length === 0 || !startDate || !endDate || !tpl) {
    return null;
  }
  return { portIds, startDate, endDate, templateId: tpl.id };
}

async function loadRows(): Promise<void> {
  const query = currentQuery();
  const seq = ++requestSeq;
  if (!query) {
    rows.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const result = await fetchFullAssets({
      portIds: query.portIds,
      startDate: query.startDate,
      endDate: query.endDate,
      penetrationMode: props.penetrationMode,
      templateId: query.templateId,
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
  const query = currentQuery();
  if (!query || exporting.value) return;
  exporting.value = true;
  try {
    await downloadBlobFile('/api/analytics/holding/full-assets/export', {
      portIds: query.portIds,
      startDate: query.startDate,
      endDate: query.endDate,
      penetrationMode: props.penetrationMode,
      templateId: query.templateId,
    }, `holding_full_assets_${query.startDate}_${query.endDate}.csv`);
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
    () => props.penetrationMode, activeTemplateId, () => props.refreshTick],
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
  <div class="full-asset-tab">
    <div class="tab-toolbar">
      <span class="tab-summary">
        产品 × 日期 × 资产 · 区间 {{ dateRange[0] || '--' }} 至 {{ dateRange[1] || '--' }}
      </span>
      <MetricTemplateBar
        :templates="templates"
        :active-template-id="activeTemplateId"
        :loading="bucket.loading"
        @select="metricStore.selectTemplate(MODULE_KEY, $event)"
        @open-modal="modalVisible = true"
      />
    </div>

    <MetricDataTable
      :catalog="catalog"
      :selected-codes="metricCodes"
      :rows="rows"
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
.full-asset-tab {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.tab-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.tab-summary {
  font-size: 12px;
  color: var(--color-muted);
}
</style>
