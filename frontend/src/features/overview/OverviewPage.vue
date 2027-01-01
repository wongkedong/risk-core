<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import MetricSectionGrid from '@/components/MetricSectionGrid.vue';
import MetricTemplateBar from '@/components/MetricTemplateBar.vue';
import MetricTemplateModal from '@/components/MetricTemplateModal.vue';
import MetricTrendPanel from '@/components/MetricTrendPanel.vue';
import type {
  MetricTrendSeries,
  MetricValueItem,
  RangeKey,
  SaveMetricTemplatePayload,
} from '@/core/metricGrouping';
import { shiftIsoDate, useContextStore } from '@/stores/context';
import { useMetricStore } from '@/stores/metric';
import { fetchOverviewSummary, fetchOverviewTrends } from './api';
import type { OverviewSnapshotDto } from './types';

const MODULE_KEY = 'overview';
const RANGE_DAYS: Record<Exclude<RangeKey, 'YTD'>, number> = {
  '1M': 30, '3M': 90, '6M': 180, '1Y': 365,
};

const context = useContextStore();
const metricStore = useMetricStore();
const bucket = computed(() => metricStore.getBucket(MODULE_KEY));
const catalog = computed(() => bucket.value.catalog);
const templates = computed(() => bucket.value.templates);
const activeTemplateId = computed(() => bucket.value.activeTemplateId);
const activeTemplate = computed(() => metricStore.activeTemplate(MODULE_KEY));
const trendCodes = computed(() => activeTemplate.value?.trendMetricCodes ?? []);

const items = ref<MetricValueItem[]>([]);
const dates = ref<string[]>([]);
const series = ref<MetricTrendSeries[]>([]);
const loading = ref(false);
const trendLoading = ref(false);
const rangeKey = ref<RangeKey>('3M');
const modalVisible = ref(false);
const saving = ref(false);
let requestSeq = 0;

function rangeStart(bizDate: string, key: RangeKey): string {
  return key === 'YTD' ? `${bizDate.slice(0, 4)}-01-01` : shiftIsoDate(bizDate, -RANGE_DAYS[key]);
}

function resetData(): void {
  items.value = [];
  dates.value = [];
  series.value = [];
}

async function loadData(): Promise<void> {
  const seq = ++requestSeq;
  const portId = context.selectedPortId;
  const bizDate = context.bizDate;
  const tpl = activeTemplate.value;
  if (!portId || !bizDate || !tpl) {
    resetData();
    loading.value = false;
    trendLoading.value = false;
    return;
  }
  const templateId = tpl.id;
  const hasTrends = tpl.trendMetricCodes.length > 0;
  loading.value = true;
  trendLoading.value = hasTrends;
  try {
    const snapshot: OverviewSnapshotDto | null = await fetchOverviewSummary(portId, bizDate, templateId);
    if (seq !== requestSeq) return;
    items.value = snapshot?.items ?? [];
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
  if (!hasTrends) {
    dates.value = [];
    series.value = [];
    if (seq === requestSeq) trendLoading.value = false;
    return;
  }
  const startDate = rangeStart(bizDate, rangeKey.value);
  if (!startDate) {
    dates.value = [];
    series.value = [];
    if (seq === requestSeq) trendLoading.value = false;
    return;
  }
  try {
    const trend = await fetchOverviewTrends(portId, startDate, bizDate, templateId);
    if (seq !== requestSeq) return;
    dates.value = trend?.dates ?? [];
    series.value = trend?.series ?? [];
  } finally {
    if (seq === requestSeq) trendLoading.value = false;
  }
}

function handleChangeRange(key: RangeKey): void {
  rangeKey.value = key;
  void loadData();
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

watch([() => context.selectedPortId, () => context.bizDate, activeTemplateId, activeTemplate], () => {
  void loadData();
}, { immediate: true });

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
          组合 {{ context.selectedPortId || '--' }} · 业务日 {{ context.bizDate || '--' }}
        </div>
      </div>
      <MetricTemplateBar
        :templates="templates"
        :active-template-id="activeTemplateId"
        :loading="bucket.loading"
        @select="metricStore.selectTemplate(MODULE_KEY, $event)"
        @open-modal="modalVisible = true"
      />
    </div>

    <MetricSectionGrid
      :catalog="catalog"
      :selected-codes="activeTemplate?.metricCodes ?? []"
      :values="items"
      :loading="loading"
    />

    <MetricTrendPanel
      v-if="trendCodes.length > 0"
      :catalog="catalog"
      :trend-codes="trendCodes"
      :dates="dates"
      :series="series"
      :range-key="rangeKey"
      :loading="trendLoading"
      @change-range="handleChangeRange"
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

.section-subtab {
  font-size: 12px;
  color: var(--color-muted);
}
</style>
