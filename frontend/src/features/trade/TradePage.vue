<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { formatMoney, formatText } from '@/core/format';
import { useContextStore } from '@/stores/context';
import { fetchTrades } from './api';
import type { TradeItemDto } from './types';

interface ColumnDef {
  label: string;
  prop: keyof TradeItemDto;
  kind: 'text' | 'number';
}

const MAX_RANGE_DAYS = 366;
const PAGE_SIZES = [20, 50, 100, 200];
const MS_PER_DAY = 86400000;

const COLUMNS: ColumnDef[] = [
  { label: '交易号', prop: 'tradeId', kind: 'text' },
  { label: '交易日期', prop: 'tranDate', kind: 'text' },
  { label: '证券代码', prop: 'secId', kind: 'text' },
  { label: '交易方向', prop: 'tranSide', kind: 'text' },
  { label: '数量', prop: 'longQuantity', kind: 'number' },
  { label: '全价', prop: 'fullPrice', kind: 'number' },
  { label: '成交金额', prop: 'longAmount', kind: 'number' },
  { label: '交易费用', prop: 'longTranFee', kind: 'number' },
  { label: '佣金', prop: 'tranCommision', kind: 'number' },
  { label: '交易状态', prop: 'tranStatus', kind: 'text' },
  { label: '经办机构', prop: 'dealDep', kind: 'text' },
];

const context = useContextStore();
const multiPortHint = computed(() => context.selectedPortIds.length > 1);
const rows = ref<TradeItemDto[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(50);
const loading = ref(false);
const invalidRange = ref(false);
let requestSeq = 0;

const rangeLabel = computed(() => {
  const [start, end] = context.dateRange;
  return `${start || '--'} 至 ${end || '--'}`;
});

function parseIsoDate(date: string): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date);
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const utc = Date.UTC(year, month - 1, day);
  const check = new Date(utc);
  if (
    check.getUTCFullYear() !== year
    || check.getUTCMonth() !== month - 1
    || check.getUTCDate() !== day
  ) {
    return null;
  }
  return utc;
}

function validateRange(): boolean {
  const [startDate, endDate] = context.dateRange;
  const start = parseIsoDate(startDate);
  const end = parseIsoDate(endDate);
  if (start === null || end === null || start > end) {
    invalidRange.value = true;
    ElMessage.warning('开始日期不能晚于结束日期');
    return false;
  }
  if (Math.round((end - start) / MS_PER_DAY) > MAX_RANGE_DAYS) {
    invalidRange.value = true;
    ElMessage.warning('查询区间不能超过 366 天');
    return false;
  }
  invalidRange.value = false;
  return true;
}

function cellText(row: TradeItemDto, col: ColumnDef): string {
  const value: unknown = row[col.prop];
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

async function loadTrades(): Promise<void> {
  const [startDate, endDate] = context.dateRange;
  const portId = context.selectedPortId;
  const seq = ++requestSeq;
  if (!portId || !validateRange()) {
    rows.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const result = await fetchTrades({ portId, startDate, endDate, page: page.value, size: size.value });
    if (seq !== requestSeq) return;
    rows.value = result.items ?? [];
    total.value = result.total ?? 0;
  } finally {
    if (seq === requestSeq) loading.value = false;
  }
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void loadTrades();
}

function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void loadTrades();
}

watch([() => context.selectedPortId, () => context.dateRange], () => {
  page.value = 1;
  void loadTrades();
}, { immediate: true });
</script>

<template>
  <div class="trade-page">
    <div class="section-head">
      <div>
        <h2 class="section-title">
          交易分析
        </h2>
        <div class="section-subinfo">
          组合 {{ context.selectedPortId || '--' }} · 区间 {{ rangeLabel }}
        </div>
        <div
          v-if="multiPortHint"
          class="multi-port-hint"
        >
          当前明细按首个选中组合展示
        </div>
      </div>
      <div
        v-if="invalidRange"
        class="range-warning"
      >
        查询区间无效，请调整顶部日期范围
      </div>
    </div>

    <div class="table-card">
      <el-table
        v-loading="loading"
        :data="rows"
        border
        stripe
        size="small"
        empty-text="暂无交易流水"
      >
        <el-table-column
          v-for="col in COLUMNS"
          :key="col.prop"
          :label="col.label"
          :prop="col.prop"
          :align="col.kind === 'text' ? 'left' : 'right'"
          :min-width="col.prop === 'tradeId' || col.prop === 'secId' ? 190 : 110"
        >
          <template #default="scope">
            <span>{{ cellText(scope.row, col) }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="PAGE_SIZES"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.trade-page {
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

.range-warning {
  font-size: 12px;
  color: #b45309;
}

.table-card {
  padding: 12px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.pagination-wrap {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
</style>
