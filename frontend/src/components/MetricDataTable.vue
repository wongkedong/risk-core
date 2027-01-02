<script setup lang="ts">
import { computed } from 'vue';
import { Download } from '@element-plus/icons-vue';
import { formatDate, formatMetricValue } from '@/core/format';
import type { MetricDefDto } from '@/core/metricGrouping';
import type { DictTranslate } from '@/stores/dict';

interface MetricValueCell {
  metricCode: string;
  numericValue: number | string | null;
  textValue: string | null;
}

interface MetricTableRow {
  portId: string;
  portName: string | null;
  bizDate: string | null;
  secId?: string | null;
  secName?: string | null;
  items: MetricValueCell[];
}

const props = withDefaults(defineProps<{
  catalog: MetricDefDto[];
  selectedCodes: string[];
  rows: MetricTableRow[];
  total: number;
  page: number;
  size: number;
  showDateColumn?: boolean;
  showSecColumn?: boolean;
  loading?: boolean;
  /** 全量导出请求进行中：按钮 loading 防连点。 */
  exportLoading?: boolean;
  /** 可选字典翻译函数（由页面层传入 dictStore.translateDict，保持零 Store 耦合）。 */
  formatDict?: DictTranslate;
}>(), {
  showDateColumn: true,
  showSecColumn: false,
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
const NUMERIC_FORMATS = new Set(['NAV', 'AMOUNT', 'NUMBER', 'RATIO', 'PERCENT']);

const columns = computed<MetricDefDto[]>(() => {
  const byCode = new Map(props.catalog.map((def) => [def.metricCode, def]));
  const result: MetricDefDto[] = [];
  for (const code of props.selectedCodes) {
    const def = byCode.get(code);
    if (def) {
      result.push(def);
    }
  }
  return result;
});

function isNumeric(def: MetricDefDto): boolean {
  return NUMERIC_FORMATS.has(def.formatType);
}

function cellText(row: MetricTableRow, def: MetricDefDto): string {
  const item = row.items?.find((entry) => entry.metricCode === def.metricCode);
  const formatted = formatMetricValue(
    item?.numericValue ?? null,
    item?.textValue ?? null,
    def.formatType,
    def.decimalPlaces,
    def.unit,
  );
  // 码值类指标（def.dictType）渲染层翻译；仅影响展示，不改变原始码值
  if (props.formatDict && def.dictType && item) {
    const rawCode = typeof item.numericValue === 'string' && item.numericValue.trim() !== ''
      ? item.numericValue
      : item.textValue;
    if (rawCode !== null && rawCode !== undefined && String(rawCode).trim() !== '') {
      return props.formatDict(def.dictType, rawCode);
    }
  }
  return formatted;
}

function handleCurrentChange(nextPage: number): void {
  emit('update:page', nextPage);
}

function handleSizeChange(nextSize: number): void {
  emit('update:size', nextSize);
}
</script>

<template>
  <div class="metric-table">
    <div class="table-toolbar">
      <span class="table-summary">共 {{ total }} 条记录</span>
      <el-button
        size="small"
        :icon="Download"
        :loading="exportLoading"
        :disabled="rows.length === 0 || exportLoading"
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
        label="产品名称"
        fixed="left"
        min-width="180"
      >
        <template #default="scope">
          <div class="port-cell">
            <span class="port-name">{{ scope.row.portName || scope.row.portId }}</span>
            <span class="port-id">{{ scope.row.portId }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column
        v-if="showDateColumn"
        label="统计日期"
        fixed="left"
        width="120"
      >
        <template #default="scope">
          <span class="tabular-nums">{{ formatDate(scope.row.bizDate) }}</span>
        </template>
      </el-table-column>

      <el-table-column
        v-if="showSecColumn"
        label="证券名称"
        fixed="left"
        min-width="180"
      >
        <template #default="scope">
          <div class="port-cell">
            <span class="port-name">{{ scope.row.secName || scope.row.secId || '--' }}</span>
            <span class="port-id">{{ scope.row.secId || '' }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column
        v-for="def in columns"
        :key="def.metricCode"
        :label="def.metricName"
        :align="isNumeric(def) ? 'right' : 'left'"
        min-width="130"
      >
        <template #default="scope">
          <span :class="{ 'tabular-nums': isNumeric(def) }">
            {{ cellText(scope.row, def) }}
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
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="handleCurrentChange"
        @size-change="handleSizeChange"
      />
    </div>
  </div>
</template>

<style scoped>
.metric-table {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.table-summary {
  font-size: 12px;
  color: var(--color-muted);
}

.port-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.35;
}

.port-name {
  color: var(--color-ink);
}

.port-id {
  font-size: 12px;
  color: var(--color-muted);
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
}
</style>
