<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { fetchCkTableColumns, fetchCkTables } from './api';
import type { DryRunResultDto } from './reportTypes';
import type { CkColumnInfoDto, CkTableInfoDto } from './types';

const sqlTemplate = defineModel<string>('sqlTemplate', { required: true });
const props = defineProps<{
  dryRun: DryRunResultDto | null;
  dryErrors: string[];
  dryRunning: boolean;
  saving: boolean;
}>();
const emit = defineEmits<{ dryRun: [] }>();

const tables = ref<CkTableInfoDto[]>([]);
const columns = ref<CkColumnInfoDto[]>([]);
const selectedTable = ref('');
const selectedColumn = ref('');
const loadingColumns = ref(false);

const selectedColumnInfo = computed<CkColumnInfoDto | null>(() =>
  columns.value.find((column) => column.columnName === selectedColumn.value) ?? null);

onMounted(() => {
  void loadTables();
});

async function loadTables(): Promise<void> {
  try {
    tables.value = (await fetchCkTables()) ?? [];
  } catch {
    tables.value = [];
  }
}

async function loadColumns(tableName: string): Promise<void> {
  loadingColumns.value = true;
  try {
    columns.value = (await fetchCkTableColumns(tableName)) ?? [];
  } catch {
    columns.value = [];
  } finally {
    loadingColumns.value = false;
  }
}

function handleTableChange(value: unknown): void {
  const tableName = typeof value === 'string' ? value : '';
  selectedTable.value = tableName;
  selectedColumn.value = '';
  columns.value = [];
  if (tableName) {
    void loadColumns(tableName);
  }
}
</script>

<template>
  <section class="editor-section">
    <div class="section-head">
      受控 SQL 编排
      <span class="section-hint">单条 SELECT，FROM 目标表必须命中 RegisteredCkTable 白名单，强制 :portIds 与日期占位符</span>
    </div>
    <div class="sql-ref-row">
      <span class="field-label">表/列参考</span>
      <el-select
        :model-value="selectedTable"
        size="small"
        filterable
        placeholder="选择已注册 CK 表"
        class="ref-select"
        @update:model-value="handleTableChange"
      >
        <el-option v-for="table in tables" :key="table.tableName" :label="`${table.tableName}（${table.label}）`" :value="table.tableName" />
      </el-select>
      <el-select
        v-model="selectedColumn"
        size="small"
        filterable
        clearable
        :loading="loadingColumns"
        placeholder="查看物理列"
        class="ref-select"
        :disabled="columns.length === 0"
      >
        <el-option v-for="column in columns" :key="column.columnName" :label="`${column.columnName} · ${column.dataType}`" :value="column.columnName" />
      </el-select>
      <span v-if="selectedColumnInfo" class="ref-comment">
        {{ selectedColumnInfo.comment || selectedColumnInfo.dataType }}
      </span>
    </div>
    <el-input
      v-model="sqlTemplate"
      type="textarea"
      :rows="7"
      class="sql-input"
      placeholder="SELECT ... FROM ... WHERE PORT_ID IN (:portIds) AND ..."
    />
    <div class="dry-run-row">
      <el-button size="small" type="primary" :loading="dryRunning || saving" @click="emit('dryRun')">
        试运行校验（LIMIT 5）
      </el-button>
      <span class="section-hint">用 1 个测试组合 + 1 天日期执行 LIMIT 5 并自动推演输出列</span>
    </div>
    <div v-if="props.dryErrors.length > 0" class="dry-errors">
      <div v-for="(error, idx) in props.dryErrors" :key="idx" class="dry-error">{{ error }}</div>
    </div>
    <template v-if="props.dryRun && props.dryRun.columns.length > 0">
      <div class="preview-title">试运行预览（前 5 行）</div>
      <el-table :data="props.dryRun.rows ?? []" border size="small" max-height="200" empty-text="试运行未返回数据行">
        <el-table-column
          v-for="(column, idx) in props.dryRun.columns"
          :key="column.columnKey"
          :label="`${column.columnKey} · ${column.inferredFormatType}`"
          min-width="120"
        >
          <template #default="{ row }">{{ row.values[idx] ?? '--' }}</template>
        </el-table-column>
      </el-table>
    </template>
  </section>
</template>

<style scoped>
.editor-section { padding: 10px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-surface); }
.section-head { margin-bottom: 8px; font-size: 13px; font-weight: 600; color: var(--color-ink); }
.section-hint { margin-left: 8px; font-size: 12px; font-weight: 400; color: var(--color-muted); }
.field-label { width: 82px; flex-shrink: 0; font-size: 12px; color: var(--color-muted); }
.sql-ref-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 8px; }
.ref-select { width: 220px; }
.ref-comment { font-size: 12px; color: var(--color-muted); }
.sql-input :deep(textarea) { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; }
.dry-run-row { display: flex; align-items: center; gap: 8px; margin-top: 8px; }
.dry-errors { margin-top: 8px; padding: 8px 10px; border: 1px solid var(--color-danger-border); border-radius: 4px; background: var(--color-danger-soft); }
.dry-error { font-size: 12px; color: var(--color-danger); }
.preview-title { margin: 10px 0 6px; font-size: 12px; font-weight: 600; color: var(--color-ink); }
</style>
