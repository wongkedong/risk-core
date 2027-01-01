<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { Download } from '@element-plus/icons-vue';
import { formatMoney, formatText } from '@/core/format';
import { useContextStore } from '@/stores/context';
import { fetchHoldings, fetchPenetrateTypes } from './api';
import { exportHoldingsCsv } from './csvExport';
import type { HoldingItemDto } from './types';

interface ColumnDef {
  label: string;
  prop: keyof HoldingItemDto;
  kind: 'text' | 'number' | 'gl';
}

const COLUMNS: ColumnDef[] = [
  { label: '证券代码', prop: 'secId', kind: 'text' },
  { label: '证券名称', prop: 'secName', kind: 'text' },
  { label: '穿透类型', prop: 'penetrateType', kind: 'text' },
  { label: '会计分类', prop: 'accountClassType', kind: 'text' },
  { label: '持仓数量', prop: 'holdingAmount', kind: 'number' },
  { label: '全价', prop: 'fullPrice', kind: 'number' },
  { label: '全价市值', prop: 'fullMv', kind: 'number' },
  { label: '净成本', prop: 'netCost', kind: 'number' },
  { label: '总盈亏', prop: 'totalGl', kind: 'gl' },
  { label: '浮盈亏', prop: 'urGl', kind: 'gl' },
  { label: '已实现盈亏', prop: 'rGl', kind: 'gl' },
  { label: '币种', prop: 'ccy', kind: 'text' },
];

const context = useContextStore();
const multiPortHint = computed(() => context.selectedPortIds.length > 1);
const penetrateTypes = ref<string[]>([]);
const penetrateType = ref('');
const rows = ref<HoldingItemDto[]>([]);
const keyword = ref('');
const loading = ref(false);
let requestSeq = 0;

const filteredRows = computed<HoldingItemDto[]>(() => {
  const term = keyword.value.trim().toLowerCase();
  if (!term) {
    return rows.value;
  }
  return rows.value.filter((row) => (
    (row.secId ?? '').toLowerCase().includes(term)
    || (row.secName ?? '').toLowerCase().includes(term)
  ));
});

function cellValue(row: HoldingItemDto, col: ColumnDef): unknown {
  return col.prop === 'rGl' ? (row.rGl ?? row.rgl) : row[col.prop];
}

function cellText(row: HoldingItemDto, col: ColumnDef): string {
  const value: unknown = cellValue(row, col);
  if (col.kind === 'text') {
    return formatText(typeof value === 'string' ? value : null);
  }
  if (
    typeof value === 'number'
    || typeof value === 'string'
    || value === null
    || value === undefined
  ) {
    return formatMoney(value);
  }
  return '--';
}

function glClass(row: HoldingItemDto, col: ColumnDef): string {
  if (col.kind !== 'gl') {
    return '';
  }
  const value: unknown = cellValue(row, col);
  const num = typeof value === 'number'
    ? value
    : typeof value === 'string' ? Number(value.trim()) : NaN;
  if (!Number.isFinite(num) || num === 0) {
    return 'gl-zero';
  }
  return num > 0 ? 'gl-pos' : 'gl-neg';
}

async function loadPenetrateAndHoldings(): Promise<void> {
  const { selectedPortId: portId, bizDate } = context;
  const seq = ++requestSeq;
  if (!portId || !bizDate) {
    penetrateTypes.value = [];
    penetrateType.value = '';
    rows.value = [];
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const types = await fetchPenetrateTypes(portId, bizDate);
    if (seq !== requestSeq) return;
    penetrateTypes.value = types ?? [];
    penetrateType.value = '';
    const items = await fetchHoldings(portId, bizDate);
    if (seq !== requestSeq) return;
    rows.value = items;
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

async function loadHoldings(): Promise<void> {
  const { selectedPortId: portId, bizDate } = context;
  const seq = ++requestSeq;
  if (!portId || !bizDate) {
    rows.value = [];
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const filter = penetrateType.value;
    const items = await fetchHoldings(portId, bizDate, filter);
    if (seq !== requestSeq) return;
    rows.value = items;
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

function handleExport(): void {
  exportHoldingsCsv(filteredRows.value, context.selectedPortId, context.bizDate);
}

watch([() => context.selectedPortId, () => context.bizDate], () => {
  void loadPenetrateAndHoldings();
}, { immediate: true });
</script>

<template>
  <div class="holding-page">
    <div class="section-head">
      <div>
        <h2 class="section-title">
          持仓分析
        </h2>
        <div class="section-subinfo">
          组合 {{ context.selectedPortId || '--' }} · 业务日 {{ context.bizDate || '--' }}
        </div>
        <div
          v-if="multiPortHint"
          class="multi-port-hint"
        >
          当前明细按首个选中组合展示
        </div>
      </div>
      <div class="toolbar">
        <el-select
          v-model="penetrateType"
          placeholder="穿透类型：全部"
          class="penetrate-select"
          @change="loadHoldings"
        >
          <el-option
            label="全部"
            value=""
          />
          <el-option
            v-for="type in penetrateTypes"
            :key="type"
            :label="type"
            :value="type"
          />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="搜索证券代码/名称"
          clearable
          class="keyword-input"
        />
        <el-button
          :icon="Download"
          :disabled="filteredRows.length === 0"
          @click="handleExport"
        >
          导出 CSV
        </el-button>
      </div>
    </div>

    <div class="table-card">
      <el-table
        v-loading="loading"
        :data="filteredRows"
        border
        stripe
        size="small"
        empty-text="暂无持仓数据"
      >
        <el-table-column
          v-for="col in COLUMNS"
          :key="col.prop"
          :label="col.label"
          :prop="col.prop"
          :align="col.kind === 'text' ? 'left' : 'right'"
          min-width="110"
        >
          <template #default="scope">
            <span :class="glClass(scope.row, col)">
              {{ cellText(scope.row, col) }}
            </span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.holding-page {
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

.multi-port-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #b45309;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.penetrate-select {
  width: 180px;
}

.keyword-input {
  width: 220px;
}

.table-card {
  padding: 12px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.gl-pos {
  color: #DC2626;
}

.gl-neg {
  color: #16A34A;
}

.gl-zero {
  color: var(--color-muted);
}
</style>
