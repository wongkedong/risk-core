<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import ReportFilterBar from './ReportFilterBar.vue';
import TabularDataTable from './TabularDataTable.vue';
import { exportReportCsv, queryReport } from './api';
import type {
  ReportFilterDef,
  ReportFilterParam,
  TabularCell,
  TabularColumnMeta,
} from './types';
import { useDictStore } from '@/stores/dict';
import { useNavigationStore } from '@/stores/navigation';
import { useContextStore } from '@/stores/context';

const route = useRoute();
const navigationStore = useNavigationStore();
const context = useContextStore();
const dictStore = useDictStore();

const reportCode = computed<string>(() =>
  (typeof route.params.reportCode === 'string' ? route.params.reportCode : ''));
const menuItem = computed(() => navigationStore.findMenu(`/reports/${reportCode.value}`)?.item ?? null);
const filters = computed<ReportFilterDef[]>(() => menuItem.value?.filters ?? []);
const reportTitle = computed(() => menuItem.value?.label || reportCode.value || '台账报表');
const dateMode = computed(() => menuItem.value?.dateMode ?? 'AS_OF_DATE');

const columns = ref<TabularColumnMeta[]>([]);
const rows = ref<TabularCell[][]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(50);
const loading = ref(false);
const exporting = ref(false);
const filterValues = ref<Record<string, string>>({});
let requestSeq = 0;

const dateModeText = computed(() => {
  const [start, end] = context.dateRange;
  if (dateMode.value === 'DATE_RANGE') {
    return `区间 ${start || '--'} ~ ${end || '--'}`;
  }
  return `截面日 ${end || '--'}`;
});

function buildDefaultFilters(defs: readonly ReportFilterDef[]): Record<string, string> {
  const values: Record<string, string> = {};
  for (const def of defs) {
    if (def.defaultValue !== null && def.defaultValue !== undefined) {
      values[def.filterKey] = String(def.defaultValue);
    } else {
      values[def.filterKey] = def.filterType === 'BOOLEAN' ? 'false' : '';
    }
  }
  return values;
}

function buildFilterParams(): ReportFilterParam[] {
  return filters.value.map((def) => ({
    filterKey: def.filterKey,
    value: filterValues.value[def.filterKey] ?? '',
  }));
}

async function load(): Promise<void> {
  const code = reportCode.value;
  const [startDate, endDate] = context.dateRange;
  const portIds = [...context.selectedPortIds];
  const seq = ++requestSeq;
  if (!code || portIds.length === 0 || !startDate || !endDate) {
    columns.value = [];
    rows.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const result = await queryReport(code, {
      portIds,
      startDate,
      endDate,
      filters: buildFilterParams(),
      page: page.value,
      size: size.value,
    });
    if (seq !== requestSeq) {
      return;
    }
    columns.value = result?.columns ?? [];
    rows.value = result?.rows ?? [];
    total.value = result?.total ?? 0;
  } catch {
    if (seq === requestSeq) {
      columns.value = [];
      rows.value = [];
      total.value = 0;
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

function handleFilterUpdate(value: Record<string, string>): void {
  filterValues.value = value;
}

function handleSearch(): void {
  page.value = 1;
  void load();
}

function handleReset(): void {
  filterValues.value = buildDefaultFilters(filters.value);
  page.value = 1;
  void load();
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void load();
}

function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void load();
}

async function handleExport(): Promise<void> {
  const code = reportCode.value;
  const [startDate, endDate] = context.dateRange;
  const portIds = [...context.selectedPortIds];
  if (!code || portIds.length === 0 || !startDate || !endDate || exporting.value) {
    return;
  }
  exporting.value = true;
  try {
    await exportReportCsv(code, {
      portIds,
      startDate,
      endDate,
      filters: buildFilterParams(),
      page: page.value,
      size: size.value,
    });
  } finally {
    exporting.value = false;
  }
}

// 切换台账必须重置筛选与页码并递增 requestSeq，防止旧响应覆盖新台账数据
watch(reportCode, (code) => {
  const target = navigationStore.findMenu(`/reports/${code}`)?.item;
  filterValues.value = buildDefaultFilters(target?.filters ?? []);
  page.value = 1;
  requestSeq += 1;
  columns.value = [];
  rows.value = [];
  total.value = 0;
  void load();
}, { immediate: true });

watch(
  [() => context.selectedPortIds.join(','), () => context.dateRange.join(','),
    () => context.refreshTick],
  () => {
    page.value = 1;
    void load();
  },
);
</script>

<template>
  <div class="ledger-report">
    <div class="report-head">
      <div>
        <h2 class="report-title">
          {{ reportTitle }}
        </h2>
        <div class="report-subinfo">
          <el-tag size="small" effect="plain" class="date-mode-tag">
            {{ dateModeText }}
          </el-tag>
          <span>组合 {{ context.selectedPortIds.length }} 个 · 区间 {{ context.dateRange[0] || '--' }} 至 {{ context.dateRange[1] || '--' }}</span>
        </div>
      </div>
    </div>

    <ReportFilterBar
      :filters="filters"
      :model-value="filterValues"
      :loading="loading"
      :exporting="exporting"
      @update:model-value="handleFilterUpdate"
      @search="handleSearch"
      @reset="handleReset"
      @export="handleExport"
    />

    <TabularDataTable
      :columns="columns"
      :rows="rows"
      :total="total"
      :page="page"
      :size="size"
      :loading="loading"
      :export-loading="exporting"
      :format-dict="dictStore.translateDict"
      @update:page="handlePageChange"
      @update:size="handleSizeChange"
      @export-csv="handleExport"
    />
  </div>
</template>

<style scoped>
.ledger-report {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.report-title {
  margin: 0 0 4px;
  font-size: 18px;
  font-weight: 600;
  color: var(--color-ink);
}

.report-subinfo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--color-muted);
}

.date-mode-tag {
  font-weight: 500;
}
</style>
