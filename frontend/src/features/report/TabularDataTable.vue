<script setup lang="ts">
import { computed } from 'vue';
import { Download } from '@element-plus/icons-vue';
import type { DictTranslate } from '@/stores/dict';
import type { TabularCell, TabularColumnMeta } from './types';

interface IndexedColumn {
  column: TabularColumnMeta;
  index: number;
}

const props = withDefaults(defineProps<{
  columns: TabularColumnMeta[];
  rows: TabularCell[][];
  total: number;
  page: number;
  size: number;
  loading?: boolean;
  exportLoading?: boolean;
  formatDict?: DictTranslate;
}>(), {
  loading: false,
  exportLoading: false,
  formatDict: undefined,
});

const emit = defineEmits<{
  'update:page': [page: number];
  'update:size': [size: number];
  exportCsv: [];
}>();

const PAGE_SIZES = [20, 50, 100, 200];
const NUMERIC_FORMATS = new Set([
  'NAV', 'AMOUNT', 'NUMBER', 'RATIO', 'PERCENT', 'PERCENT_VALUE',
]);

const visibleColumns = computed<IndexedColumn[]>(() =>
  props.columns
    .map((column, index) => ({ column, index }))
    .filter((entry) => entry.column.visible !== false));

function isNumeric(column: TabularColumnMeta): boolean {
  return !column.dictType && NUMERIC_FORMATS.has((column.formatType || '').toUpperCase());
}

function cellText(row: TabularCell[], column: TabularColumnMeta, index: number): string {
  const raw = row[index];
  if (raw === null || raw === undefined || raw === '') {
    return '--';
  }
  const text = String(raw);
  if (column.dictType && props.formatDict) {
    return props.formatDict(column.dictType, text);
  }
  return text;
}

function onPageChange(nextPage: number): void {
  emit('update:page', nextPage);
}

function onSizeChange(nextSize: number): void {
  emit('update:size', nextSize);
}
</script>

<template>
  <div class="tabular-table">
    <div class="table-toolbar">
      <span class="table-summary">共 {{ total }} 条记录</span>
      <el-button
        size="small"
        :icon="Download"
        :loading="exportLoading"
        :disabled="rows.length === 0 && total === 0"
        @click="emit('exportCsv')"
      >
        全量导出
      </el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      stripe
      size="small"
      empty-text="暂无数据"
    >
      <el-table-column
        v-for="entry in visibleColumns"
        :key="entry.column.columnKey"
        :label="entry.column.title || entry.column.columnKey"
        :align="isNumeric(entry.column) ? 'right' : 'left'"
        min-width="130"
      >
        <template #default="{ row }">
          <span :class="{ 'tabular-nums': isNumeric(entry.column) }">
            {{ cellText(row, entry.column, entry.index) }}
          </span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-wrap">
      <el-pagination
        :current-page="page"
        :page-size="size"
        :page-sizes="PAGE_SIZES"
        :total="total"
        background
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </div>
  </div>
</template>

<style scoped>
.tabular-table {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.table-summary {
  font-size: 12px;
  color: var(--color-muted);
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
